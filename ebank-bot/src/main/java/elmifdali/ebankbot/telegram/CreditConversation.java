package elmifdali.ebankbot.telegram;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// The credit request being written in a Telegram chat. It stays in this map until the client answers "oui":
// nothing is sent to credit-service before, so a conversation left halfway creates no request.
class CreditConversation {
    static final BigDecimal MIN_AMOUNT = new BigDecimal("1000");
    static final BigDecimal MAX_AMOUNT = new BigDecimal("2000000");
    static final Duration LIFETIME = Duration.ofMinutes(15);
    private static final Pattern NUMBER = Pattern.compile("(\\d[\\d\\s\\u00a0\\u202f.,]*)\\s*(k|ans?|années?|mois)?", Pattern.CASE_INSENSITIVE);

    enum Step { AMOUNT, DURATION, CONFIRM }

    record Draft(Step step, BigDecimal amount, Integer months, Instant updatedAt) {
        Draft next(Step step, BigDecimal amount, Integer months, Instant now) {
            return new Draft(step, amount, months, now);
        }
    }

    private final Map<String, Draft> drafts = new ConcurrentHashMap<>();
    private final Clock clock;

    CreditConversation(Clock clock) {
        this.clock = clock;
    }

    Optional<Draft> draft(String userId) {
        Draft draft = drafts.get(userId);
        if (draft != null && draft.updatedAt().plus(LIFETIME).isBefore(clock.instant())) {
            drafts.remove(userId); // abandoned: dropped without a trace
            return Optional.empty();
        }
        return Optional.ofNullable(draft);
    }

    void save(String userId, Draft draft) {
        drafts.put(userId, draft);
    }

    void forget(String userId) {
        drafts.remove(userId);
    }

    Draft start() {
        return new Draft(Step.AMOUNT, null, null, clock.instant());
    }

    Instant now() {
        return clock.instant();
    }

    // "50000", "50 000", "50000,50", "50k", "50 000 MAD"
    static Optional<BigDecimal> amountOf(String text) {
        Matcher m = NUMBER.matcher(text);
        if (!m.find()) return Optional.empty();
        String digits = m.group(1).replaceAll("[\\s\\u00a0\\u202f]", "").replaceAll("[.,]$", "");
        int sep = Math.max(digits.lastIndexOf(','), digits.lastIndexOf('.'));
        // a separator followed by 1 or 2 digits is the decimal point, otherwise a thousands separator
        String normal = sep >= 0 && digits.length() - sep - 1 <= 2
                ? digits.substring(0, sep).replaceAll("[.,]", "") + "." + digits.substring(sep + 1)
                : digits.replaceAll("[.,]", "");
        if (normal.isEmpty() || normal.equals(".")) return Optional.empty();
        BigDecimal value = new BigDecimal(normal);
        if ("k".equalsIgnoreCase(m.group(2))) value = value.multiply(new BigDecimal(1000));
        return value.scale() > 2 ? Optional.empty() : Optional.of(value);
    }

    // "24", "24 mois", "2 ans"
    static Optional<Integer> monthsOf(String text) {
        Matcher m = NUMBER.matcher(text);
        if (!m.find()) return Optional.empty();
        String digits = m.group(1).replaceAll("[\\s\\u00a0\\u202f]", "");
        if (!digits.matches("\\d{1,4}")) return Optional.empty();
        int value = Integer.parseInt(digits);
        String unit = m.group(2) == null ? "" : m.group(2).toLowerCase(Locale.ROOT);
        return Optional.of(unit.startsWith("an") ? value * 12 : value);
    }

    static boolean inRange(BigDecimal amount) {
        return amount.compareTo(MIN_AMOUNT) >= 0 && amount.compareTo(MAX_AMOUNT) <= 0;
    }

    static boolean inRange(int months) {
        return months >= 3 && months <= 360;
    }

    static boolean isYes(String text) {
        return text.strip().replaceAll("[.!\\s]+$", "").toLowerCase(Locale.ROOT).matches("oui|yes|confirmer");
    }

    static boolean isNo(String text) {
        return text.strip().replaceAll("[.!\\s]+$", "").toLowerCase(Locale.ROOT).matches("non|no|annuler|/annuler");
    }

    static String mad(BigDecimal amount) {
        NumberFormat format = NumberFormat.getNumberInstance(Locale.FRANCE);
        format.setMinimumFractionDigits(2);
        format.setMaximumFractionDigits(2);
        return format.format(amount.setScale(2, RoundingMode.UNNECESSARY)).replace(' ', ' ') + " MAD";
    }
}
