package dev.dealscout.domain.post;

/**
 * The wording of a post, kept out of the code so it can follow the audience's language.
 * Placeholders: {from} and {to} are prices, {link} is the offer link.
 *
 * @param lowestPriceHook headline used when the price is the lowest in the last 30 days
 * @param priceFromTo line with the usual price and the current one
 * @param priceOnly line with the current price, when there is no trustworthy usual price
 * @param link line with the offer link
 * @param inviteLabel line shown above the channel invite link
 * @param maxNameLength product names longer than this are shortened at a word boundary
 */
public record PostTemplate(
    String lowestPriceHook,
    String priceFromTo,
    String priceOnly,
    String link,
    String inviteLabel,
    int maxNameLength) {}
