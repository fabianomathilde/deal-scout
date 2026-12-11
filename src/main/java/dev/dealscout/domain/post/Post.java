package dev.dealscout.domain.post;

/**
 * A ready-to-share post for one offer: a picture and the text that goes with it.
 *
 * @param imageUrl product picture, or null
 * @param text message text; *asterisks* mark bold in WhatsApp
 */
public record Post(String imageUrl, String text) {}
