# deal-scout

deal-scout finds the offers worth sharing in each product category. It does not pick whatever is on sale: it looks for products that are really cheaper than usual, that are selling well right now, and that pay a decent affiliate commission, then sends a short ranked list to a private chat for a person to review.

The first source is the Shopee Affiliate Open API. Other marketplaces can be added behind the same model.

## How it works

Each run is a short batch job:

1. **Collect.** For every category in `categories.json`, query the Shopee Affiliate API by keyword and by category id, sorted by sales.
2. **Record.** Upsert one record per product and append a snapshot of price, total sales, rating and commission. The last 30 days of snapshots live inside the product record, so a run costs one read and one write per product.
3. **Filter.** Drop products that fail any rule below.
4. **Score.** Rank what is left from 0 to 100.
5. **Review.** Create a short affiliate link for the top N of each category, write a ready-to-share post for each one, and send them to a private Telegram chat (or print them). Nothing is published automatically.

### Filters

| Rule | Default |
| --- | --- |
| Rating | at least 4.5 |
| Total sales | at least 300 (home) / 100 (tech) |
| Earning per sale (price x commission) | at least R$ 1.00 |
| Real discount, once 7 days of history exist | price below the product's own 30-day median |
| Fake discount | rejected when the marketplace reports 20%+ off but the price is within 5% of the median |
| Inflated before the sale | rejected when the price was raised 15%+ above the median in the last 15 days |
| Already sent | not sent again for 7 days |

### Score

```
score = 100 x (wD*D + wV*V + wG*G + wC*C + wN*N)
```

| Signal | Meaning |
| --- | --- |
| D, discount | 1 - price / 30-day median; 40% or more counts as full. With less than 7 days of history, the reported discount is used at half weight. |
| V, velocity | sales per day over the last 3 days, as a percentile within the category |
| G, earning | price x commission rate, as a percentile within the category |
| C, trust | (rating - 4.5) / 0.5, plus 0.2 for an official store, capped at 1 |
| N, novelty | never sent before, and the offer has an end date |

Weights are set per category in `src/main/resources/categories.json` and must add up to 1. Each category lists search keywords, used by every source, and optional marketplace category ids under `sourceCategories` (for example `"shopee": [100]`).

On the first run there is no history yet, so velocity is estimated from total sales and the list leans on the reported discount. The ranking gets sharper after about a week of runs.

### Posts

Each offer in the review comes as the product picture with a caption ready to copy into a WhatsApp channel (`*text*` is bold there):

```
MENOR PREÇO DOS ÚLTIMOS 30 DIAS

*Product name*

🔥 De *R$279,99* por *R$179*

🛒 https://affiliate-link

📲 Link do grupo de ofertas:
https://channel-invite-link
```

- The headline is "lowest price in 30 days" when that is true; otherwise one of the category's `hooks`, picked per product.
- The "from" price is the product's own 30-day median once there is a week of history, so a post never advertises an inflated list price. Before that it comes from the marketplace's reported discount, and below 5% off only the current price is shown.
- The invite link comes from `INVITE_LINKS`, one per category.
- The wording lives in `src/main/resources/post-template.json` and the category hooks in `categories.json`. They are in Brazilian Portuguese because that is the audience; everything else in the project is in English.

## Requirements

- Java 21 (Maven comes with the wrapper)
- A Shopee affiliate account with Open API access (App ID and secret)
- Optional: a Telegram bot and the id of the private chat that receives the review list
- For production: a Google Cloud project with Firestore, Cloud Run, Cloud Scheduler, Artifact Registry and Secret Manager

## Configuration

All settings come from environment variables. Secrets never go in the repository. See `.env.example`.

| Variable | Required | Default | Notes |
| --- | --- | --- | --- |
| `SHOPEE_APP_ID` | yes | | |
| `SHOPEE_APP_SECRET` | yes | | |
| `SHOPEE_ENDPOINT` | no | Shopee Brazil endpoint | |
| `STORE` | no | `firestore` | `memory` keeps nothing between runs |
| `TELEGRAM_BOT_TOKEN` | no | | with `TELEGRAM_CHAT_ID`, sends the list to Telegram; otherwise it is printed |
| `TELEGRAM_CHAT_ID` | no | | |
| `TRACKING_TAG` | no | `review` | first sub id on every affiliate link; the category key is the second |
| `CATEGORIES_FILE` | no | bundled file | path to your own `categories.json` |
| `PAGES_PER_QUERY` | no | `1` | pages of 50 offers per keyword and category id |
| `INVITE_LINKS` | no | | channel invite link per category, e.g. `home=https://...,tech=https://...` |
| `POST_TEMPLATE_FILE` | no | bundled file | path to your own `post-template.json` |

## Run locally

You only need Java 21. The Maven wrapper (`./mvnw`, or `mvnw.cmd` on Windows) downloads Maven on first use.

1. Create your local settings file and fill in the App ID and secret from the Open API page of the Shopee affiliate portal:

   ```bash
   cp .env.example .env
   ```

   `.env` is git-ignored. On start the app reads it from the current folder; real environment variables win over it, so production never depends on the file. Keep `STORE=memory` for a first run.

2. Build and run the tests:

   ```bash
   ./mvnw verify
   ```

3. Run once:

   ```bash
   java -jar target/deal-scout.jar
   ```

   With no Telegram settings, the ranked list and the posts are printed to the terminal. Each run makes about one API call per keyword and category id, plus one short link per offer sent.

With the Firestore emulator, so history is kept between runs (needs the Google Cloud CLI):

```bash
gcloud emulators firestore start --host-port=localhost:8080
# in another terminal, with STORE=firestore in .env
export FIRESTORE_EMULATOR_HOST=localhost:8080
export GOOGLE_CLOUD_PROJECT=deal-scout-local
java -jar target/deal-scout.jar
```

### First-run errors

| Shopee code | Meaning | What to check |
| --- | --- | --- |
| 10020 | Invalid signature or credential, or request expired | `SHOPEE_APP_ID` and `SHOPEE_APP_SECRET` in `.env` (no spaces or quotes left over), and that the computer clock is set automatically |
| 10031, 10035 | No access to the Open API | Open API access in the affiliate portal |
| 10032 to 10034 | Affiliate account problem | The affiliate account itself |
| 10030 | Rate limit | Wait and run again; the client already retries twice |

`Missing environment variable SHOPEE_APP_ID` means `.env` is not in the folder you ran the command from.

## Deploy (production only)

The workflow in `.github/workflows/ci.yml` runs the tests on every push and pull request. On a push to `main` it also builds the image and deploys a Cloud Run job, once the repository variables below exist. It signs in with Workload Identity Federation, so no key file is stored in GitHub.

One-time setup in a dedicated Google Cloud project:

1. Enable the Firestore, Cloud Run, Cloud Scheduler, Artifact Registry, Secret Manager and IAM Credentials APIs.
2. Create a Firestore database in Native mode and an Artifact Registry Docker repository named `deal-scout`.
3. Create the secrets `shopee-app-id` and `shopee-app-secret` (and `telegram-bot-token` and `telegram-chat-id` if you use Telegram).
4. Create two service accounts: a runtime account with Firestore User and Secret Manager Secret Accessor, and a deploy account with Cloud Run Admin, Artifact Registry Writer and Service Account User on the runtime account.
5. Create a Workload Identity pool and provider for GitHub, limited to this repository, and let it impersonate the deploy account.
6. Add these repository variables in GitHub: `GCP_PROJECT_ID`, `GCP_REGION` (default `southamerica-east1`), `GCP_WIF_PROVIDER`, `GCP_DEPLOY_SA`, `GCP_RUNTIME_SA`, `TELEGRAM_ENABLED=true` if you use Telegram, and `INVITE_LINKS` for the post footer.

Then schedule the job, for example every two hours from 8:00 to 22:00 in São Paulo time:

```bash
gcloud scheduler jobs create http deal-scout-runs \
  --location southamerica-east1 \
  --schedule "0 8-22/2 * * *" \
  --time-zone "America/Sao_Paulo" \
  --uri "https://run.googleapis.com/v2/projects/PROJECT_ID/locations/southamerica-east1/jobs/deal-scout:run" \
  --http-method POST \
  --oauth-service-account-email SCHEDULER_SA_EMAIL
```

The scheduler service account needs the Cloud Run Invoker role on the job.

### Cost

At this size it fits in the free tiers: about 500 products and 8 runs a day are roughly 4,000 Firestore reads and 4,000 writes a day (free up to 50,000 and 20,000), and a few minutes of Cloud Run job time a day. Cloud Scheduler gives 3 free jobs per billing account. Free tiers are shared by every project on the same billing account.

## Architecture

The code follows a hexagonal (ports and adapters) layout. The core knows nothing about Shopee, Firestore or Telegram; each of those sits behind a port, so a new marketplace or database is a new adapter and the core stays untouched.

```
                 +--------------------------- core ---------------------------+
  App (batch) -> | CollectOffersUseCase -> CollectOffersService -> Scorer      | -> OfferSource       <- ShopeeOfferSource
                 |                          Product, Snapshot, Offer, Category | -> AffiliateLinks    <- ShopeeOfferSource
                 |                                                             | -> ProductRepository <- Firestore / in-memory
                 +-------------------------------------------------------------+ -> ReviewNotifier    <- Telegram / console
```

```
src/main/java/dev/dealscout
  App.java                     composition root and driving adapter; runs once and exits
  config/                      settings from the environment, categories file
  domain/                      Product, Snapshot, Offer, Category, Weights
  domain/scoring/              filters and score (pure functions of the history)
  domain/post/                 post text for each offer
  application/                 CollectOffersService, the use case
  application/port/in/         CollectOffersUseCase
  application/port/out/        OfferSource, AffiliateLinks, ProductRepository, ReviewNotifier
  adapter/out/shopee/          Shopee Affiliate API client, request signing, offer mapping
  adapter/out/firestore/       Firestore repository
  adapter/out/memory/          in-memory repository for local runs and tests
  adapter/out/notification/    Telegram and console review messages
```

`ArchitectureTest` (ArchUnit) fails the build if a dependency points outwards, for example from the domain to an adapter, or from the core to Jackson or the Google Cloud libraries.

To add a marketplace, implement `OfferSource` (and `AffiliateLinks` if it can make links), add its category ids under `sourceCategories` in `categories.json`, and register it in `App`.

## Notes

- Uses only the official Shopee Affiliate API. No scraping.
- Affiliate links carry sub ids (`TRACKING_TAG`, category key), so sales can be traced back to the list they came from.
- Review before sharing: prices change, and the score is a filter, not a guarantee.

