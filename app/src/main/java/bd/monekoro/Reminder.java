package bd.monekoro;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.*;

/** Kokhon ki mone korate hobe tar hishab. Android chara, tai JVM e test kora jay. */
final class Reminder {
    String id, title, repeat; // repeat: daily | weekly | every | once
    boolean med, before;
    List<LocalTime> times = new ArrayList<>();
    Set<Integer> days = new HashSet<>(); // ISO: 1 = Monday
    int every = 1;
    LocalDate start;
    LocalDateTime created;
    LocalDate until; // course er shesh din; null = shob somoy
    String food = "", photo = ""; // food: "" | before | after
    double stock = -1, dose = 1; // stock -1 = hishab rakha hoy na

    static final class Event {
        final Reminder r;
        final LocalDateTime at;
        final boolean before;

        Event(Reminder r, LocalDateTime at, boolean before) {
            this.r = r; this.at = at; this.before = before;
        }
        LocalDateTime fireAt() { return before ? at.minusDays(1) : at; }
        String key() { return r.id + "|" + at + (before ? "|b" : ""); }
    }

    boolean on(LocalDate d) {
        if (d.isBefore(start) || until != null && d.isAfter(until)) return false;
        switch (repeat) {
            case "daily": return true;
            case "weekly": return days.contains(d.getDayOfWeek().getValue());
            case "every": return ChronoUnit.DAYS.between(start, d) % every == 0;
            default: return d.equals(start);
        }
    }

    List<Event> eventsFor(LocalDate d) {
        List<Event> out = new ArrayList<>();
        if (on(d)) for (LocalTime t : times) {
            out.add(new Event(this, d.atTime(t), false));
            if (before) out.add(new Event(this, d.atTime(t), true));
        }
        return out;
    }

    /** (from, to] er modhye je gulo bajar kotha. */
    List<Event> due(LocalDateTime from, LocalDateTime to) {
        List<Event> out = new ArrayList<>();
        for (LocalDate d = from.toLocalDate(); !d.isAfter(to.toLocalDate().plusDays(1)); d = d.plusDays(1))
            for (Event e : eventsFor(d))
                if (e.fireAt().isAfter(from) && !e.fireAt().isAfter(to) && e.fireAt().isAfter(created)) out.add(e);
        return out;
    }

    /** now er por prothom event; na thakle null. */
    Event next(LocalDateTime now, boolean includeBefore) {
        LocalDate base = now.toLocalDate().isAfter(start) ? now.toLocalDate() : start;
        Event best = null;
        for (int i = 0; i <= Math.max(7, every) + 1; i++)
            for (Event e : eventsFor(base.plusDays(i)))
                if ((includeBefore || !e.before) && e.fireAt().isAfter(now)
                        && (best == null || e.fireAt().isBefore(best.fireAt()))) best = e;
        return best;
    }

    String what() { return title + (food.equals("before") ? ", খাওয়ার আগে" : food.equals("after") ? ", খাওয়ার পর" : ""); }

    /** Samner 5 diner jonno oshudh kom porbe? Course shesh hole r lagbe na, tai tokhon false. */
    boolean low(LocalDateTime now) {
        if (stock < 0) return false;
        int n = 0;
        for (int i = 0; i <= 5; i++)
            for (Event e : eventsFor(now.toLocalDate().plusDays(i)))
                if (!e.before && e.at.isAfter(now) && !e.at.isAfter(now.plusDays(5))) n++;
        return n * dose > stock;
    }

    String stockText() {
        return stock <= 0 ? title + " শেষ হয়ে গেছে, কিনে আনো।"
                : title + " আর " + bn(stock == Math.rint(stock) ? "" + (long) stock : "" + stock) + "টা আছে, কিনে রেখো।";
    }

    static String bn(String s) {
        StringBuilder b = new StringBuilder();
        for (char c : s.toCharArray()) b.append(c >= '0' && c <= '9' ? (char) (c - '0' + '০') : c);
        return b.toString();
    }

    /** "সন্ধ্যা ৬টা" / "সকাল ৮টা ৩০ মিনিট" */
    static String clock(LocalTime t) {
        int h = t.getHour(), m = t.getMinute();
        String part = h < 4 ? "রাত" : h < 6 ? "ভোর" : h < 12 ? "সকাল" : h < 15 ? "দুপুর" : h < 18 ? "বিকেল" : h < 20 ? "সন্ধ্যা" : "রাত";
        return bn(part + " " + (h % 12 == 0 ? 12 : h % 12) + "টা" + (m == 0 ? "" : " " + m + " মিনিট"));
    }

    /** "সন্ধ্যা ৬টায়" / "সকাল ৮টা ৩০ মিনিটে" */
    static String atClock(LocalTime t) { return clock(t) + (t.getMinute() == 0 ? "য়" : "ে"); }

    /** Je kotha ta phone bolbe. */
    static String say(Event e, String name, LocalDateTime now, boolean again) {
        String hi = name.isEmpty() ? "" : name + ", ", t = e.r.what();
        LocalTime at = e.at.toLocalTime();
        if (e.before) {
            String day = e.at.toLocalDate().equals(now.toLocalDate()) ? "আজ" : "আগামীকাল";
            return hi + day + " " + atClock(at) + " তোমার " + (e.r.med ? "ওষুধ খাওয়ার কথা: " : "একটা কাজ আছে: ") + t + "। মনে রেখো।";
        }
        if (again) return hi + "আবার মনে করিয়ে দিচ্ছি। " + (e.r.med ? "ওষুধ: " : "কাজ: ") + t + "।";
        if (Duration.between(e.at, now).toMinutes() >= 10)
            return hi + atClock(at) + " তোমার " + (e.r.med ? "ওষুধ খাওয়ার" : "একটা কাজের") + " কথা ছিল: " + t
                    + "। " + (e.r.med ? "খেয়েছ কি না দেখে নাও।" : "করেছ কি না দেখে নাও।");
        return hi + "এখন " + clock(at) + " বাজে। "
                + (e.r.med ? "তোমার ওষুধ খাওয়ার সময় হয়েছে: " : "তোমার কাজের সময় হয়েছে: ") + t + "।";
    }
}
