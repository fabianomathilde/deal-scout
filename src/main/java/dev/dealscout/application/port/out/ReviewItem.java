package dev.dealscout.application.port.out;

import dev.dealscout.domain.post.Post;
import dev.dealscout.domain.scoring.ScoredOffer;

/** One offer to review, with the post ready to share. */
public record ReviewItem(ScoredOffer offer, Post post) {}
