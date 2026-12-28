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
 * literal text given to {@link #of} or {@link #key} has both translations.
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

    /**
     * Marks an English text that is stored or returned in English (a report title kept in audit records) and
     * translated later with {@link #of}; {@code ServerTextTest} checks its translations too.
     */
    public static String key(String english) {
        return english;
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
        // Security notice e-mails (map 1.17, D-244); the sentences are those of the console's notice bell.
        text("ClassGuard: security notice", "ClassGuard: xavfsizlik bildirishnomasi",
                "ClassGuard: уведомление безопасности");
        text("Unusual sign-in of {email} from a new browser ({browser}) and a new network ({network}).",
                "{email} hisobiga yangi brauzer ({browser}) va yangi tarmoqdan ({network}) g'ayrioddiy kirish.",
                "Необычный вход в учётную запись {email} из нового браузера ({browser}) и новой сети ({network}).");
        text("Unusual sign-in of {email} from a new browser and a new network ({network}).",
                "{email} hisobiga yangi brauzer va yangi tarmoqdan ({network}) g'ayrioddiy kirish.",
                "Необычный вход в учётную запись {email} из нового браузера и новой сети ({network}).");
        text("Unusual sign-in from a new browser and a new network ({network}).",
                "Yangi brauzer va yangi tarmoqdan ({network}) g'ayrioddiy kirish.",
                "Необычный вход из нового браузера и новой сети ({network}).");
        text("Your password was reset.", "Parolingiz tiklandi.", "Ваш пароль сброшен.");
        text("Your password was changed.", "Parolingiz o'zgartirildi.", "Ваш пароль изменён.");
        text("Your second factor was reset by {by}. You set up a new one at sign-in.",
                "Ikkinchi bosqichingiz {by} tomonidan bekor qilindi. Kirishda yangisini sozlaysiz.",
                "Ваш второй фактор сбросил(а) {by}. Настройте новый при входе.");
        text("Your second factor was reset. You set up a new one at sign-in.",
                "Ikkinchi bosqichingiz bekor qilindi. Kirishda yangisini sozlaysiz.",
                "Ваш второй фактор сброшен. Настройте новый при входе.");
        text("A recovery code was used to sign in.", "Kirish uchun tiklash kodi ishlatildi.",
                "Для входа использован код восстановления.");
        text("A recovery code was used to sign in. {count} codes are left.",
                "Kirish uchun tiklash kodi ishlatildi. {count} ta kod qoldi.",
                "Для входа использован код восстановления. Остался {count} код.|Для входа использован код"
                        + " восстановления. Осталось {count} кода.|Для входа использован код восстановления."
                        + " Осталось {count} кодов.");
        text("All your sessions were ended by {by}.", "Barcha seanslaringiz {by} tomonidan tugatildi.",
                "Все ваши сеансы завершил(а) {by}.");
        text("All your sessions were ended.", "Barcha seanslaringiz tugatildi.", "Все ваши сеансы завершены.");
        text("There is a new security notice in the ClassGuard console.",
                "ClassGuard konsolida yangi xavfsizlik bildirishnomasi bor.",
                "В консоли ClassGuard новое уведомление безопасности.");
        text("If this was not you, sign in to the ClassGuard console and change your password, or tell an owner of"
                + " your organization.",
                "Agar bu siz bo'lmasangiz, ClassGuard konsoliga kiring va parolingizni o'zgartiring yoki tashkilotingiz"
                        + " egasiga xabar bering.",
                "Если это были не вы, войдите в консоль ClassGuard и смените пароль или сообщите владельцу вашей"
                        + " организации.");
        text("You get this e-mail because ClassGuard sends the security notices of your account to your address. The"
                + " same notice is in the console (the bell at the top).",
                "Bu xat sizga ClassGuard hisobingizning xavfsizlik bildirishnomalarini manzilingizga yuborgani uchun"
                        + " keldi. Xuddi shu bildirishnoma konsolda ham bor (yuqoridagi qo'ng'iroqcha).",
                "Вы получили это письмо, потому что ClassGuard отправляет уведомления безопасности вашей учётной"
                        + " записи на ваш адрес. То же уведомление есть в консоли (колокольчик вверху).");
        text("{by} reset the second factor of {email} soon after its password. The reset takes effect at {time}"
                + " (UTC) unless the user or an owner stops it in the console.",
                "{by} {email} hisobining ikkinchi bosqichini parolidan ko'p o'tmay bekor qildi. Foydalanuvchi yoki"
                        + " ega konsolda to'xtatmasa, bu {time} (UTC) da kuchga kiradi.",
                "{by} сбросил(а) второй фактор {email} вскоре после пароля. Сброс вступит в силу в {time} (UTC),"
                        + " если пользователь или владелец не остановит его в консоли.");
        text("{by} reset the password of {email} soon after its second factor. The reset takes effect at {time}"
                + " (UTC) unless the user or an owner stops it in the console.",
                "{by} {email} hisobining parolini ikkinchi bosqichidan ko'p o'tmay tikladi. Foydalanuvchi yoki ega"
                        + " konsolda to'xtatmasa, bu {time} (UTC) da kuchga kiradi.",
                "{by} сбросил(а) пароль {email} вскоре после второго фактора. Сброс вступит в силу в {time} (UTC),"
                        + " если пользователь или владелец не остановит его в консоли.");
        text("{by} stopped the waiting reset of {email}.", "{by} {email} hisobining kutilayotgan tiklashini to'xtatdi.",
                "{by} остановил(а) ожидающий сброс {email}.");
        // Access recovery by the Platform Operator (FR-IAM-006, D-247)
        text("The Platform Operator started an access recovery for the owner {email} (lost: {lost}). Reason: {reason}."
                + " Contact used: {contact}. It can be completed from {time} (UTC); any owner can stop it in the console.",
                "Platforma operatori {email} egasi uchun kirishni tiklashni boshladi (yo'qolgan: {lost}). Sabab: {reason}."
                        + " Foydalanilgan aloqa: {contact}. U {time} (UTC) dan keyin yakunlanishi mumkin; istalgan ega uni"
                        + " konsolda to'xtata oladi.",
                "Оператор платформы начал восстановление доступа владельца {email} (утрачено: {lost}). Причина: {reason}."
                        + " Использованный контакт: {contact}. Его можно завершить с {time} (UTC); любой владелец может"
                        + " остановить его в консоли.");
        text("{by} stopped the access recovery of {email}.", "{by} {email} uchun kirishni tiklashni to'xtatdi.",
                "{by} остановил(а) восстановление доступа {email}.");
        text("The access recovery of {email} was completed (lost: {lost}).",
                "{email} uchun kirishni tiklash yakunlandi (yo'qolgan: {lost}).",
                "Восстановление доступа {email} завершено (утрачено: {lost}).");
        // E-mail verification (map 1.16, D-243)
        text("ClassGuard: your confirmation code", "ClassGuard: tasdiqlash kodingiz",
                "ClassGuard: ваш код подтверждения");
        text("Your code to confirm this e-mail address in ClassGuard: {code}",
                "ClassGuard'da ushbu e-pochta manzilini tasdiqlash kodingiz: {code}",
                "Ваш код для подтверждения этого адреса электронной почты в ClassGuard: {code}");
        text("The code is valid for 15 minutes. Enter it in the ClassGuard console where you asked for it. If you did"
                + " not sign in to ClassGuard, ignore this e-mail and tell an owner of your organization.",
                "Kod 15 daqiqa amal qiladi. Uni so'ragan joyingizda, ClassGuard konsolida kiriting. Agar siz"
                        + " ClassGuard'ga kirmagan bo'lsangiz, bu xatga e'tibor bermang va tashkilotingiz egasiga xabar"
                        + " bering.",
                "Код действует 15 минут. Введите его в консоли ClassGuard там, где вы его запросили. Если вы не входили"
                        + " в ClassGuard, не обращайте внимания на это письмо и сообщите владельцу вашей организации.");
        // Alert e-mails (map 12.7, D-225, D-226)
        text("ClassGuard alert: {line}", "ClassGuard ogohlantirishi: {line}", "Оповещение ClassGuard: {line}");
        text("ClassGuard: {count} new alerts", "ClassGuard: {count} ta yangi ogohlantirish",
                "ClassGuard: {count} новое оповещение|ClassGuard: {count} новых оповещения|ClassGuard: {count} новых"
                        + " оповещений");
        text("New alerts on computers you look after:", "Siz kuzatadigan kompyuterlarda yangi ogohlantirishlar:",
                "Новые оповещения на компьютерах, за которыми вы следите:");
        // Room alerts (map 22.3, 22.5, D-283).
        text("ClassGuard room alert: {line}", "ClassGuard xona ogohlantirishi: {line}",
                "ClassGuard: оповещение кабинета: {line}");
        text("ClassGuard: {count} new room alerts", "ClassGuard: {count} ta yangi xona ogohlantirishi",
                "ClassGuard: {count} новое оповещение кабинетов|ClassGuard: {count} новых оповещения кабинетов"
                        + "|ClassGuard: {count} новых оповещений кабинетов");
        text("New alerts in rooms you look after:", "Siz kuzatadigan xonalarda yangi ogohlantirishlar:",
                "Новые оповещения в кабинетах, за которыми вы следите:");
        text("a camera reported a safety event", "kamera xavfsizlik hodisasini xabar qildi",
                "камера сообщила о событии безопасности");
        text("more people than the room's capacity", "odamlar xona sig'imidan ko'p",
                "людей больше, чем вмещает кабинет");
        text("CO2 is high", "CO2 yuqori", "высокий уровень CO2");
        text("too cold", "juda sovuq", "слишком холодно");
        text("too warm", "juda issiq", "слишком жарко");
        text("air too dry", "havo juda quruq", "воздух слишком сухой");
        text("air too humid", "havo juda nam", "воздух слишком влажный");
        text("You get this e-mail because you turned on alert e-mails in the ClassGuard console (Alerts page, My"
                + " notifications).",
                "Bu xat sizga ClassGuard konsolida ogohlantirish xatlarini yoqqaningiz uchun keldi (Ogohlantirishlar"
                        + " sahifasi, Mening bildirishnomalarim).",
                "Вы получили это письмо, потому что включили письма об оповещениях в консоли ClassGuard (страница"
                        + " «Оповещения», «Мои уведомления»).");
        text("ClassGuard: alert not handled for {minutes} minutes",
                "ClassGuard: ogohlantirish {minutes} daqiqa davomida ko'rib chiqilmadi",
                "ClassGuard: оповещение не обработано в течение {minutes} мин");
        text("ClassGuard: {count} alerts not handled for {minutes} minutes",
                "ClassGuard: {count} ta ogohlantirish {minutes} daqiqa davomida ko'rib chiqilmadi",
                "ClassGuard: {count} оповещение не обработано в течение {minutes} мин|ClassGuard: {count}"
                        + " оповещения не обработаны в течение {minutes} мин|ClassGuard: {count} оповещений не"
                        + " обработано в течение {minutes} мин");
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
        // D-271: disk and battery health.
        text("a disk reports a problem (SMART)", "disk muammo haqida xabar bermoqda (SMART)",
                "диск сообщает о проблеме (SMART)");
        text("the battery holds less than half of its design capacity",
                "batareya loyihaviy sig'imining yarmidan kamini saqlaydi",
                "батарея держит меньше половины проектной ёмкости");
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
                "Hisobot CSV fayl sifatida ilova qilingan. Siz uni {name} ClassGuard'da rejalashtirgani uchun"
                        + " olyapsiz; eksport huquqi bor foydalanuvchi oluvchilarni Hisobotlar sahifasida o'zgartira"
                        + " oladi.",
                "Отчёт приложен файлом CSV. Вы получили его, потому что его отправку в ClassGuard запланировал"
                        + " пользователь {name}; изменить получателей на странице «Отчёты» может пользователь с"
                        + " правом экспорта.");

        // Reports (map section 15)
        text("generated {time}", "tuzilgan {time}", "построен {time}");
        text("state now", "hozirgi holat", "текущее состояние");
        text("from {from} to {to}", "{from} dan {to} gacha", "с {from} по {to}");
        text("(cut: the report is larger than stored)", "(qisqartirildi: hisobot saqlanadigan hajmdan katta)",
                "(обрезано: отчёт больше сохраняемого объёма)");
        text("Devices", "Qurilmalar", "Устройства");
        text("Every computer with its state, connection, room, hardware, free disk space and open alerts.",
                "Har bir kompyuter: holati, ulanishi, xonasi, jihozlari, bo'sh disk joyi va ochiq ogohlantirishlari.",
                "Каждый компьютер: состояние, подключение, кабинет, оборудование, свободное место на диске и открытые"
                        + " оповещения.");
        text("Name", "Nomi", "Название");
        text("Operating system", "Operatsion tizim", "Операционная система");
        text("State", "Holati", "Состояние");
        text("Connection", "Ulanish", "Подключение");
        text("Last seen", "Oxirgi aloqa", "Последняя связь");
        text("Branch", "Filial", "Филиал");
        text("Room", "Xona", "Кабинет");
        text("Agent version", "Agent versiyasi", "Версия агента");
        text("Manufacturer", "Ishlab chiqaruvchi", "Производитель");
        text("Model", "Model", "Модель");
        text("Serial number", "Seriya raqami", "Серийный номер");
        text("System", "Tizim", "Система");
        text("Free disk %", "Bo'sh disk %", "Свободно на диске, %");
        text("Programs", "Dasturlar", "Программы");
        text("Open alerts", "Ochiq ogohlantirishlar", "Открытые оповещения");
        text("Suspected copy", "Nusxa gumoni", "Подозрение на копию");
        text("Tags", "Teglar", "Теги");
        text("never connected", "hech qachon ulanmagan", "ни разу не подключался");
        text("online", "onlayn", "в сети");
        text("offline", "oflayn", "не в сети");
        text("yes", "ha", "да");
        text("no", "yo'q", "нет");
        text("active", "faol", "активен");
        text("pending", "tasdiq kutmoqda", "ожидает подтверждения");
        text("revoked", "bekor qilingan", "отозван");
        text("retired", "foydalanishdan chiqarilgan", "выведен из эксплуатации");
        text("Organization overview", "Tashkilot bo'yicha umumiy ma'lumot", "Обзор организации");
        text("Computers by state, connection and system, the structure, and open alerts by kind.",
                "Kompyuterlar holati, ulanishi va tizimi bo'yicha, tuzilma hamda turlari bo'yicha ochiq"
                        + " ogohlantirishlar.",
                "Компьютеры по состоянию, подключению и системе, структура и открытые оповещения по видам.");
        text("All computers", "Barcha kompyuterlar", "Все компьютеры");
        text("Active", "Faol", "Активные");
        text("Waiting for approval", "Tasdiq kutayotganlar", "Ожидают подтверждения");
        text("Revoked", "Bekor qilinganlar", "Отозванные");
        text("Retired", "Foydalanishdan chiqarilganlar", "Выведенные из эксплуатации");
        text("Active and online", "Faol va onlayn", "Активные и в сети");
        text("Active and offline", "Faol va oflayn", "Активные и не в сети");
        text("Suspected copies", "Nusxa deb gumon qilinganlar", "Подозреваемые копии");
        text("Branches", "Filiallar", "Филиалы");
        text("Rooms", "Xonalar", "Кабинеты");
        text("Static groups", "Statik guruhlar", "Статические группы");
        text("Computers", "Kompyuterlar", "Компьютеры");
        text("Operating systems", "Operatsion tizimlar", "Операционные системы");
        text("Structure", "Tuzilma", "Структура");
        text("Measure", "Ko'rsatkich", "Показатель");
        text("Part", "Qism", "Элемент");
        text("Number", "Soni", "Количество");
        text("Alert", "Ogohlantirish", "Оповещение");
        text("Applications", "Ilovalar", "Приложения");
        text("Installed programs by number of computers, their versions, and unwanted software found.",
                "O'rnatilgan dasturlar kompyuterlar soni bo'yicha, ularning versiyalari va topilgan keraksiz"
                        + " dasturlar.",
                "Установленные программы по числу компьютеров, их версии и найденное нежелательное ПО.");
        text("Coverage", "Qamrov", "Охват");
        text("Active computers", "Faol kompyuterlar", "Активные компьютеры");
        text("With a program list", "Dasturlar ro'yxati bilan", "Со списком программ");
        text("Program", "Dastur", "Программа");
        text("Versions", "Versiyalar", "Версии");
        text("Unwanted software found", "Topilgan keraksiz dasturlar", "Найденное нежелательное ПО");
        text("Listed name", "Ro'yxatdagi nom", "Название в списке");
        text("Computer", "Kompyuter", "Компьютер");
        text("Version", "Versiya", "Версия");
        text("Policy compliance", "Siyosatga muvofiqlik", "Соответствие политике");
        text("Whether every computer applies its current website rules, and where its rules come from.",
                "Har bir kompyuter joriy sayt qoidalarini qo'llayaptimi va qoidalari qayerdan kelgan.",
                "Применяет ли каждый компьютер текущие правила для сайтов и откуда эти правила.");
        text("applies the current rules", "joriy qoidalarni qo'llaydi", "применяет текущие правила");
        text("applies older rules", "eskiroq qoidalarni qo'llaydi", "применяет устаревшие правила");
        text("has not reported yet", "hali xabar bermagan", "ещё не сообщил");
        text("nothing delivered (no signing key)", "hech narsa yetkazilmagan (imzo kaliti yo'q)",
                "ничего не доставлено (нет ключа подписи)");
        text("none", "yo'q", "нет");
        text("device", "qurilma", "устройство");
        text("group", "guruh", "группа");
        text("room", "xona", "кабинет");
        text("branch", "filial", "филиал");
        text("organization", "tashkilot", "организация");
        text("Summary", "Xulosa", "Сводка");
        text("Rules", "Qoidalar", "Правила");
        text("Applied at", "Qo'llangan vaqti", "Время применения");
        text("Rule set (level)", "Qoidalar to'plami (daraja)", "Набор правил (уровень)");
        text("Web filtering", "Veb-filtrlash", "Веб-фильтрация");
        text("Website rule sets, their rooms, how many computers apply them and how many lookups the DNS filter"
                + " blocked in the last 30 days. Browsing is not recorded.",
                "Sayt qoidalari to'plamlari, ularning xonalari, ularni nechta kompyuter qo'llashi va DNS filtri oxirgi"
                        + " 30 kunda nechta so'rovni blokladi. Saytlarga kirishlar yozib olinmaydi.",
                "Наборы правил для сайтов, их кабинеты, сколько компьютеров их применяют и сколько запросов DNS-фильтр"
                        + " заблокировал за последние 30 дней. Посещения сайтов не записываются.");
        text("All rule sets", "Barcha qoidalar to'plamlari", "Все наборы правил");
        text("Blocked lookups", "Bloklangan so'rovlar", "Заблокированные запросы");
        text("Blocked lookups in the last 30 days", "Oxirgi 30 kunda bloklangan so'rovlar",
                "Заблокированные запросы за последние 30 дней");
        text("Blocked lookups by room", "Xonalar bo'yicha bloklangan so'rovlar", "Заблокированные запросы по кабинетам");
        text("Blocked lookups by day", "Kunlar bo'yicha bloklangan so'rovlar", "Заблокированные запросы по дням");
        text("Computers in no room", "Xonaga biriktirilmagan kompyuterlar", "Компьютеры вне кабинетов");
        text("Day", "Kun", "День");
        // Entries and exits report (map 22.4).
        text("Entries and exits", "Kirish va chiqishlar", "Входы и выходы");
        text("Entries and exits per room and day of the period, as the room devices counted them.",
                "Davr davomida xonalar va kunlar bo'yicha kirish va chiqishlar, xona qurilmalari sanaganidek.",
                "Входы и выходы по кабинетам и дням периода, как их посчитали устройства кабинетов.");
        text("Entries", "Kirishlar", "Входы");
        text("Exits", "Chiqishlar", "Выходы");
        text("By room", "Xonalar bo'yicha", "По кабинетам");
        text("By day", "Kunlar bo'yicha", "По дням");
        text("allow only listed sites", "faqat ro'yxatdagi saytlarga ruxsat", "разрешать только сайты из списка");
        text("block listed sites", "ro'yxatdagi saytlarni bloklash", "блокировать сайты из списка");
        text("not published", "e'lon qilinmagan", "не опубликован");
        text("version {version}", "{version}-versiya", "версия {version}");
        text("Rule sets", "Qoidalar to'plamlari", "Наборы правил");
        text("Rule set", "Qoidalar to'plami", "Набор правил");
        text("Mode", "Rejim", "Режим");
        text("Sites", "Saytlar", "Сайты");
        text("Published", "E'lon qilingan", "Опубликован");
        text("Computers following", "Unga amal qiluvchi kompyuterlar", "Компьютеры с этим набором");
        text("Applying the current version", "Joriy versiyani qo'llayotganlar", "Применяют текущую версию");
        text("Computers without website rules", "Sayt qoidalarisiz kompyuterlar", "Компьютеры без правил для сайтов");
        text("User activity", "Foydalanuvchilar faoliyati", "Активность пользователей");
        text("Sign-ins, changes and refused actions of each console user in the period, from the audit log.",
                "Davr mobaynida har bir konsol foydalanuvchisining kirishlari, o'zgarishlari va rad etilgan amallari"
                        + " (audit jurnalidan).",
                "Входы, изменения и отклонённые действия каждого пользователя консоли за период, по журналу аудита.");
        text("Console users", "Konsol foydalanuvchilari", "Пользователи консоли");
        text("User", "Foydalanuvchi", "Пользователь");
        text("Sign-ins", "Kirishlar", "Входы");
        text("Changes", "O'zgarishlar", "Изменения");
        text("Refused or failed", "Rad etilgan yoki muvaffaqiyatsiz", "Отклонено или с ошибкой");
        text("Last activity", "Oxirgi faollik", "Последняя активность");
        text("Actions", "Amallar", "Действия");
        text("Action", "Amal", "Действие");
        text("Records", "Yozuvlar", "Записи");
        text("Security", "Xavfsizlik", "Безопасность");
        text("Failed and unusual sign-ins, refused access, suspected copies, revoked devices and account resets.",
                "Muvaffaqiyatsiz va g'ayrioddiy kirishlar, ruxsat berilmagan urinishlar, nusxa gumonlari, bekor"
                        + " qilingan qurilmalar va hisoblarni tiklashlar.",
                "Неудачные и необычные входы, отказы в доступе, подозрения на копии, отозванные устройства и сбросы"
                        + " учётных записей.");
        text("Event", "Hodisa", "Событие");
        text("Events", "Hodisalar", "События");
        text("Time", "Vaqt", "Время");
        text("Result", "Natija", "Результат");
        text("Who", "Kim", "Кто");
        text("Target", "Obyekt", "Объект");
        text("Address", "Manzil", "Адрес");
    }
}
