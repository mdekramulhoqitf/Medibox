package bd.monekoro;

import java.time.*;
import java.util.*;

public class ReminderTest {
    static Reminder r(String repeat, String start, boolean before, String... times) {
        Reminder r = new Reminder();
        r.id = "x"; r.title = "নাপা"; r.med = true; r.repeat = repeat; r.before = before;
        r.start = LocalDate.parse(start); r.created = LocalDateTime.parse("2026-12-31T07:00");
        for (String t : times) r.times.add(LocalTime.parse(t));
        return r;
    }
    static LocalDateTime t(String s) { return LocalDateTime.parse(s); }
    static void eq(Object got, Object want) { if (!Objects.equals(got, want)) throw new AssertionError(got + " != " + want); }

    public static void main(String[] a) {
        Reminder d = r("daily", "2026-12-31", false, "08:00", "16:00", "21:00");
        eq(d.next(t("2026-12-31T08:00"), true).at, t("2026-12-31T16:00"));
        eq(d.next(t("2026-12-31T22:00"), true).at, t("2027-01-01T08:00"));
        eq(d.due(t("2026-12-31T15:59"), t("2026-12-31T16:00")).size(), 1);
        eq(d.due(t("2026-12-31T16:00"), t("2026-12-31T20:59")).size(), 0); // duibar bajbe na
        d.created = t("2026-12-31T09:00");
        eq(d.due(t("2026-12-31T00:00"), t("2026-12-31T10:00")).size(), 0); // banano-r ager somoy bajbe na

        Reminder w = r("weekly", "2026-12-31", false, "10:00");
        w.days.add(5); // Friday
        eq(w.next(t("2026-12-31T10:00"), true).at, t("2027-01-01T10:00"));
        eq(w.next(t("2027-01-01T10:00"), true).at, t("2027-01-08T10:00"));

        Reminder e = r("every", "2026-12-31", false, "18:00");
        e.every = 2;
        eq(e.next(t("2026-12-31T18:00"), true).at, t("2027-01-02T18:00"));
        e.every = 90;
        eq(e.next(t("2026-12-31T18:00"), true).at, t("2027-03-31T18:00"));
        e.before = true;
        eq(e.next(t("2026-12-31T18:00"), true).fireAt(), t("2027-03-30T18:00"));

        Reminder o = r("once", "2027-01-03", true, "10:00"); // BRTA: 3 din por
        o.med = false; o.title = "BRTA অফিসে যাওয়া";
        Reminder.Event b = o.next(t("2026-12-31T12:00"), true);
        eq(b.fireAt(), t("2027-01-02T10:00"));
        eq(o.due(t("2027-01-02T09:59"), t("2027-01-02T10:00")).get(0).before, true);
        eq(o.next(t("2027-01-02T10:00"), true).fireAt(), t("2027-01-03T10:00"));
        eq(o.next(t("2027-01-03T10:00"), true), null);

        Reminder c = r("daily", "2026-12-31", false, "08:00", "20:00"); // 2 diner course
        c.until = LocalDate.parse("2027-01-01");
        eq(c.next(t("2027-01-01T08:00"), true).at, t("2027-01-01T20:00"));
        eq(c.next(t("2027-01-01T20:00"), true), null);
        eq(c.low(t("2026-12-31T07:00")), false); // stock er hishab nei
        c.stock = 4; eq(c.low(t("2026-12-31T07:00")), false); // course shesh porjonto cholbe
        c.stock = 3; eq(c.low(t("2026-12-31T07:00")), true);
        c.until = null; c.stock = 10; eq(c.low(t("2026-12-31T07:00")), false);
        c.dose = 1.5; eq(c.low(t("2026-12-31T07:00")), true);
        c.stock = 2.5; eq(c.stockText(), "নাপা আর ২.৫টা আছে, কিনে রেখো।");
        c.stock = 0; eq(c.stockText(), "নাপা শেষ হয়ে গেছে, কিনে আনো।");
        c.food = "after"; eq(c.what(), "নাপা, খাওয়ার পর");

        eq(Reminder.clock(LocalTime.of(18, 0)), "সন্ধ্যা ৬টা");
        eq(Reminder.atClock(LocalTime.of(0, 5)), "রাত ১২টা ৫ মিনিটে");
        System.out.println(Reminder.say(b, "মিতা", b.fireAt(), false));
        Reminder.Event m = new Reminder.Event(r("daily", "2026-12-31", false, "18:00"), t("2026-12-31T18:00"), false);
        System.out.println(Reminder.say(m, "মিতা", t("2026-12-31T18:00"), false));
        System.out.println(Reminder.say(m, "মিতা", t("2026-12-31T18:10"), true));
        System.out.println(Reminder.say(m, "মিতা", t("2026-12-31T20:00"), false));
        System.out.println("OK");
    }
}
