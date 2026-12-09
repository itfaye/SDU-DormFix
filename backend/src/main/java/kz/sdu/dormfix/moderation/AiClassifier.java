package kz.sdu.dormfix.moderation;

import java.util.Optional;

/** Second level of chat moderation: a language model that understands context, insults and disguised words. */
public interface AiClassifier {

    /** False when no API key is configured: the word filter then works alone. */
    boolean available();

    /**
     * Whether a message must be blocked.
     *
     * @return the category (profanity, insult, hate, threat, sexual, other) when it must be blocked,
     *         empty when it is fine. Implementations must not throw: if the service is down, the message
     *         is allowed (the word filter has already looked at it).
     */
    Optional<String> blockReason(String text);
}
