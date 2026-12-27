package uz.classguard.platform.api;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Texts the server writes for people (D-236, map 20.16): e-mails, report titles and columns, CSV files. They follow the
 * organization's language ({@code uz} Latin, {@code ru}, {@code en}). The English text is the key; {@code {name}} is
 * replaced by the value of the same name. A Russian text may give three forms {@code one|few|many}, chosen by the
 * value {@code count}. A text without a translation is written in English. {@code ServerTextTest} checks that every
 * literal text given to {@link #of} has both translations.
 */
public final class ServerText {

    public static final Set<String> LANGUAGES = Set.of("uz", "ru", "en");
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{(\\w+)}");
    private static final Map<String, String> UZ = new HashMap<>();
    private static final Map<String, String> RU = new HashMap<>();

    private ServerText() {
    }

    /** The language of the organization in the session's context; Uzbek when it cannot be read. */
    public static String language(StorageSession session, OrganizationId organization) {
        return session.queryOne("SELECT language FROM app.organization WHERE id = ?", organization)
                .map(r -> r.getString("language")).filter(LANGUAGES::contains).orElse("uz");
    }

    public static String of(String language, String english) {
        return of(language, english, Map.of());
    }

    public static String of(String language, String english, Map<String, ?> values) {
        String text = switch (language == null ? "uz" : language) {
            case "en" -> english;
            case "ru" -> RU.getOrDefault(english, english);
            default -> UZ.getOrDefault(english, english);
        };
        if (text.indexOf('|') >= 0 && values.get("count") instanceof Number n) {
            String[] forms = text.split("\\|", -1);
            text = forms.length == 3 ? forms[russianForm(n.longValue())] : forms[0];
        }
        Matcher m = PLACEHOLDER.matcher(text);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            Object value = values.get(m.group(1));
            m.appendReplacement(out, Matcher.quoteReplacement(value == null ? m.group() : value.toString()));
        }
        return m.appendTail(out).toString();
    }

    /** Whether both translations exist (for the test of the texts). */
    public static boolean translated(String english) {
        return UZ.containsKey(english) && RU.containsKey(english);
    }

    /** The translations, for the placeholder test. */
    public static Map<String, String> translations(String language) {
        return Map.copyOf("ru".equals(language) ? RU : UZ);
    }

    private static int russianForm(long count) {
        long n = Math.abs(count);
        if (n % 10 == 1 && n % 100 != 11) {
            return 0;
        }
        if (n % 10 >= 2 && n % 10 <= 4 && (n % 100 < 12 || n % 100 > 14)) {
            return 1;
        }
        return 2;
    }

    private static void text(String english, String uz, String ru) {
        UZ.put(english, uz);
        RU.put(english, ru);
    }

    static {
        // Alert e-mails (map 12.7, D-225, D-226)
        text("ClassGuard alert: {line}", "ClassGuard ogohlantirishi: {line}", "Оповещение ClassGuard: {line}");
        text("ClassGuard: {count} new alerts", "ClassGuard: {count} ta yangi ogohlantirish",
                "ClassGuard: {count} новое оповещение|ClassGuard: {count} новых оповещения|ClassGuard: {count} новых"
                        + " оповещений");
        text("New alerts on computers you look after:", "Siz kuzatadigan kompyuterlarda yangi ogohlantirishlar:",
                "Новые оповещения на компьютерах, за которыми вы следите:");
        text("You get this e-mail because you turned on alert e-mails in the ClassGuard console (Alerts page, My"
                + " notifications).",
                "Bu xat sizga ClassGuard konsolida ogohlantirish xatlarini yoqqaningiz uchun keldi (Ogohlantirishlar"
                        + " sahifasi, Mening bildirishnomalarim).",
                "Вы получили это письмо, потому что включили письма об оповещениях в консоли ClassGuard (страница"
                        + " «Оповещения», «Мои уведомления»).");
        text("ClassGuard: alert not handled for {minutes} minutes",
                "ClassGuard: ogohlantirish {minutes} daqiqa davomida ko'rib chiqilmadi",
                "ClassGuard: оповещение не обработано {minutes} мин");
        text("ClassGuard: {count} alerts not handled for {minutes} minutes",
                "ClassGuard: {count} ta ogohlantirish {minutes} daqiqa davomida ko'rib chiqilmadi",
                "ClassGuard: {count} оповещение не обработано {minutes} мин|ClassGuard: {count} оповещения не"
                        + " обработаны {minutes} мин|ClassGuard: {count} оповещений не обработаны {minutes} мин");
        text("Nobody acknowledged these alerts for {minutes} minutes:",
                "Bu ogohlantirishlarni {minutes} daqiqa davomida hech kim tasdiqlamadi:",
                "Эти оповещения никто не подтвердил за {minutes} мин:");
        text("You get this e-mail as an owner of the organization. Acknowledge the alerts on the Alerts page of the"
                + " ClassGuard console.",
                "Bu xat sizga tashkilot egasi sifatida keldi. Ogohlantirishlarni ClassGuard konsolining"
                        + " Ogohlantirishlar sahifasida tasdiqlang.",
                "Вы получили это письмо как владелец организации. Подтвердите оповещения на странице «Оповещения»"
                        + " консоли ClassGuard.");
        text("and {count} more", "va yana {count} ta", "и ещё {count}");
        text("unknown computer", "noma'lum kompyuter", "неизвестный компьютер");
        text("{device}: {problem}", "{device}: {problem}", "{device}: {problem}");
        text("{device}: {problem} (critical)", "{device}: {problem} (jiddiy)", "{device}: {problem} (критично)");
        text("offline for more than 24 hours", "24 soatdan ortiq oflayn", "не в сети более 24 часов");
        text("online but sends no metrics", "onlayn, lekin ko'rsatkichlarni yubormaydi",
                "в сети, но не присылает показатели");
        text("the agent started three times or more in 24 hours", "agent 24 soatda uch marta yoki ko'proq ishga tushdi",
                "агент запускался три раза или чаще за 24 часа");
        text("the website rules cannot be applied", "sayt qoidalarini qo'llab bo'lmayapti",
                "правила для сайтов не удаётся применить");
        text("the system disk is almost full", "tizim diski deyarli to'lgan", "системный диск почти заполнен");
        text("the processor is above 90 % for 15 minutes", "protsessor 15 daqiqa davomida 90 % dan yuqori",
                "процессор загружен более чем на 90 % в течение 15 минут");
        text("memory is above 90 % for 15 minutes", "xotira 15 daqiqa davomida 90 % dan yuqori",
                "память занята более чем на 90 % в течение 15 минут");
        text("the device looks like a copy of another one", "qurilma boshqa qurilmaning nusxasiga o'xshaydi",
                "устройство похоже на копию другого");

        // Test e-mail (map 12.7)
        text("ClassGuard: test e-mail", "ClassGuard: sinov xati", "ClassGuard: тестовое письмо");
        text("This is a test e-mail from ClassGuard.\n\nThe SMTP server of your organization works: alert e-mails will"
                + " reach the users who turned them on.\n",
                "Bu ClassGuard'dan sinov xati.\n\nTashkilotingizning SMTP serveri ishlayapti: ogohlantirish xatlari"
                        + " ularni yoqqan foydalanuvchilarga yetib boradi.\n",
                "Это тестовое письмо от ClassGuard.\n\nSMTP-сервер вашей организации работает: письма об оповещениях"
                        + " дойдут до пользователей, которые их включили.\n");

        // Report e-mails (map 15.8, D-237)
        text("ClassGuard report: {title} ({day})", "ClassGuard hisoboti: {title} ({day})",
                "Отчёт ClassGuard: {title} ({day})");
        text("Period: {from} to {to} (UTC)", "Davr: {from} dan {to} gacha (UTC)", "Период: с {from} по {to} (UTC)");
        text("Built: {time}", "Tuzilgan: {time}", "Построен: {time}");
        text("Rows: {count}", "Qatorlar: {count}", "Строк: {count}");
        text("The report is attached as a CSV file. You receive it because {name} scheduled it in ClassGuard; a user"
                + " with the export permission can change the recipients on the Reports page.",
                "Hisobot CSV fayl sifatida ilova qilingan. U sizga {name} uni ClassGuard'da jadvalga qo'ygani uchun"
                        + " keldi; eksport huquqi bor foydalanuvchi oluvchilarni Hisobotlar sahifasida o'zgartira"
                        + " oladi.",
                "Отчёт приложен файлом CSV. Вы получили его, потому что {name} запланировал его в ClassGuard;"
                        + " пользователь с правом экспорта может изменить получателей на странице «Отчёты».");
    }
}
