import type { Part } from '../types';

/**
 * Shared components (States, Pager, Toasts, VerifyDialog, Badges, AuditTrail, AuditChain, NoticeBell, AlertIndicator,
 * LineChart, Logo) and the policy and group text helpers (policyText.ts, groupName.ts).
 */
const part: Part = {
  uz: {
    // States, Pager, Toasts
    Loading: 'Yuklanmoqda',
    'Could not load': "Yuklab bo'lmadi",
    'Try again': 'Qayta urinish',
    Pages: 'Sahifalar',
    Previous: 'Oldingi',
    'Page {page}': '{page}-sahifa',
    "Next": "Keyingi",
    Notifications: 'Bildirishnomalar',
    'Dismiss notification': 'Bildirishnomani yopish',

    // Verification dialog
    'Enter the 6-digit code from your authenticator app.': 'Autentifikator ilovasidagi 6 xonali kodni kiriting.',
    'Confirm it is you': 'Bu siz ekanligingizni tasdiqlang',
    'This action needs a recent second-factor check. Enter the current code from your authenticator app.':
      "Bu amal uchun ikkinchi bosqich yaqinda tekshirilgan bo'lishi kerak. Autentifikator ilovasidagi joriy kodni kiriting.",
    'Authenticator code': 'Autentifikator kodi',
    Cancel: 'Bekor qilish',
    'Checking…': 'Tekshirilmoqda…',
    Confirm: 'Tasdiqlash',

    // Badges
    'No contact for more than 30 days': "30 kundan ortiq aloqa yo'q",
    Stale: 'Eskirgan',

    // Audit trail and chain
    'No audit records for this device': "Bu qurilma uchun audit yozuvlari yo'q",
    'No audit records for this policy': "Bu siyosat uchun audit yozuvlari yo'q",
    'No audit records for this {subject}': "Bu {subject} uchun audit yozuvlari yo'q",
    'Audit trail': 'Audit tarixi',
    'Loading audit records': 'Audit yozuvlari yuklanmoqda',
    Time: 'Vaqt',
    Action: 'Amal',
    Actor: 'Bajaruvchi',
    Result: 'Natija',
    'Audit chain value': 'Audit zanjiri qiymati',
    'Loading the audit chain value': 'Audit zanjiri qiymati yuklanmoqda',
    'Every record is linked to the one before. Copy this value now and then and keep it outside ClassGuard: if an older record is ever changed or removed, the value will no longer match.':
      "Har bir yozuv oldingisiga bog'langan. Bu qiymatni vaqti-vaqti bilan nusxalab, ClassGuard'dan tashqarida saqlang: agar eski yozuv o'zgartirilsa yoki o'chirilsa, qiymat endi mos kelmaydi.",
    Position: 'Pozitsiya',
    'newest record {time}': 'eng yangi yozuv: {time}',
    'Copy value': 'Qiymatni nusxalash',
    'Copied.': 'Nusxalandi.',
    'The daily check has not run in the last two days.': "Kunlik tekshiruv so'nggi ikki kunda bajarilmadi.",
    'The last check found a problem in the audit records.': "Oxirgi tekshiruv audit yozuvlarida muammo topdi.",
    'Chain values are not saved outside the database (classguard.audit.anchor-directory).':
      "Zanjir qiymatlari ma'lumotlar bazasidan tashqarida saqlanmayapti (classguard.audit.anchor-directory).",
    'The last save of chain values outside the database failed.':
      "Zanjir qiymatlarini ma'lumotlar bazasidan tashqarida oxirgi saqlash muvaffaqiyatsiz bo'ldi.",
    'Audit chain check': 'Audit zanjirini tekshirish',
    'Loading the audit check': 'Audit tekshiruvi yuklanmoqda',
    'Last check {time}:': 'Oxirgi tekshiruv {time}:',
    passed: "muvaffaqiyatli o'tdi",
    failed: 'muvaffaqiyatsiz',
    '{chains} chains, {records} records, {compared} outside values compared':
      "{chains} ta zanjir, {records} ta yozuv, {compared} ta tashqi qiymat solishtirildi",
    'No check has run yet.': "Hali birorta tekshiruv bajarilmagan.",
    'Last outside save: {time}': 'Oxirgi tashqi saqlash: {time}',
    never: 'hech qachon',
    'Problems found': 'Topilgan muammolar',

    'QR code of the setup key for an authenticator app': 'Autentifikator ilovasi uchun sozlash kalitining QR kodi',
    'Scan it with the authenticator app, or enter the key below.': "Uni autentifikator ilovasi bilan skanerlang yoki quyidagi kalitni kiriting.",
    // Delayed second reset (FR-IAM-009/4)
    'The second factor reset of {name} waits until {time}, because the password was reset in the last 7 days.':
      "{name} ikkinchi bosqichini bekor qilish {time} gacha kutadi, chunki parol so'nggi 7 kunda tiklangan.",
    'This password works only from {time}: the second factor was reset in the last 7 days, so the reset waits 24 hours and the user and every owner can stop it. Their sessions ended now.':
      "Bu parol faqat {time} dan ishlaydi: ikkinchi bosqich so'nggi 7 kunda bekor qilingan, shuning uchun tiklash 24 soat kutadi va foydalanuvchi hamda har bir ega uni to'xtata oladi. Seanslari hozir tugatildi.",
    'The waiting reset is stopped.': "Kutilayotgan tiklash to'xtatildi.",
    'An administrator': 'Administrator',
    '{by} reset your password soon after your second factor. The new password works from {time}. If you did not ask for this, stop it now.':
      "{by} parolingizni ikkinchi bosqichingizdan ko'p o'tmay tikladi. Yangi parol {time} dan ishlaydi. Agar buni so'ramagan bo'lsangiz, hozir to'xtating.",
    '{by} reset your second factor soon after your password. It takes effect at {time}. If you did not ask for this, stop it now.':
      "{by} ikkinchi bosqichingizni parolingizdan ko'p o'tmay bekor qildi. Bu {time} da kuchga kiradi. Agar buni so'ramagan bo'lsangiz, hozir to'xtating.",
    'The password reset of {name} waits until {time}, because the second factor was reset in the last 7 days. The user and every owner were told.':
      "{name} parolini tiklash {time} gacha kutadi, chunki ikkinchi bosqich so'nggi 7 kunda bekor qilingan. Foydalanuvchi va har bir egaga xabar berildi.",
    'The second factor reset of {name} waits until {time}, because the password was reset in the last 7 days. The user and every owner were told.':
      "{name} ikkinchi bosqichini bekor qilish {time} gacha kutadi, chunki parol so'nggi 7 kunda tiklangan. Foydalanuvchi va har bir egaga xabar berildi.",
    'Stop the reset': "Tiklashni to'xtatish",
    '{by} reset the second factor of {email} soon after its password. It takes effect at {time} unless the user or an owner stops it.':
      "{by} {email} hisobining ikkinchi bosqichini parolidan ko'p o'tmay bekor qildi. Foydalanuvchi yoki ega to'xtatmasa, bu {time} da kuchga kiradi.",
    '{by} reset the password of {email} soon after its second factor. It takes effect at {time} unless the user or an owner stops it.':
      "{by} {email} hisobining parolini ikkinchi bosqichidan ko'p o'tmay tikladi. Foydalanuvchi yoki ega to'xtatmasa, bu {time} da kuchga kiradi.",
    '{by} stopped the waiting reset of {email}.': "{by} {email} hisobining kutilayotgan tiklashini to'xtatdi.",
    // E-mail verification (D-243)
    'We sent a 6-digit code to {email}. It may take a minute to arrive.':
      "{email} manziliga 6 xonali kod yubordik. U bir daqiqada yetib kelishi mumkin.",
    'A code was sent less than a minute ago. Wait a little, then ask again.':
      "Kod bir daqiqadan kamroq vaqt oldin yuborildi. Biroz kuting, keyin yana so'rang.",
    'The code could not be sent. Try again later.': "Kodni yuborib bo'lmadi. Keyinroq urinib ko'ring.",
    'Your e-mail address is confirmed.': 'E-pochta manzilingiz tasdiqlandi.',
    'The code is not right. Check the latest e-mail and try again.':
      "Kod noto'g'ri. Eng so'nggi xatni tekshiring va yana urinib ko'ring.",
    'The code has expired or was entered wrong too often. Ask for a new one.':
      "Kod muddati tugadi yoki ko'p marta noto'g'ri kiritildi. Yangisini so'rang.",
    'The code could not be checked. Try again later.': "Kodni tekshirib bo'lmadi. Keyinroq urinib ko'ring.",
    'Confirm your e-mail address {email}: enter the code we e-mailed to it.':
      "{email} e-pochta manzilingizni tasdiqlang: unga yuborgan kodimizni kiriting.",
    'Confirmation code': 'Tasdiqlash kodi',
    'Send a new code': "Yangi kod yuborish",
    Later: 'Keyinroq',
    Confirmed: 'Tasdiqlangan',
    'Not confirmed': 'Tasdiqlanmagan',
    'e-mail confirmed': 'e-pochta tasdiqlangan',
    'e-mail not confirmed': 'e-pochta tasdiqlanmagan',
    'E-mail address confirmed': 'E-pochta manzili tasdiqlandi',
    // Notices
    unknown: "noma'lum",
    'Unusual sign-in of {email} from a new browser ({browser}) and a new network ({network}).':
      "{email} hisobiga yangi brauzer ({browser}) va yangi tarmoqdan ({network}) g'ayrioddiy kirish.",
    'Unusual sign-in of {email} from a new browser and a new network ({network}).':
      "{email} hisobiga yangi brauzer va yangi tarmoqdan ({network}) g'ayrioddiy kirish.",
    'Unusual sign-in from a new browser ({browser}) and a new network ({network}).':
      "Yangi brauzer ({browser}) va yangi tarmoqdan ({network}) g'ayrioddiy kirish.",
    'Unusual sign-in from a new browser and a new network ({network}).':
      "Yangi brauzer va yangi tarmoqdan ({network}) g'ayrioddiy kirish.",
    'Your password was reset with a reset link.': 'Parolingiz tiklash havolasi orqali tiklandi.',
    'Your password was changed.': "Parolingiz o'zgartirildi.",
    'Your second factor was reset by {by}. You set up a new one at sign-in.':
      "Ikkinchi bosqichingiz {by} tomonidan bekor qilindi. Kirishda yangisini sozlaysiz.",
    'Your second factor was reset. You set up a new one at sign-in.':
      'Ikkinchi bosqichingiz bekor qilindi. Kirishda yangisini sozlaysiz.',
    'A recovery code was used to sign in. {count} codes are left.':
      'Kirish uchun tiklash kodi ishlatildi. {count} ta kod qoldi.',
    'A recovery code was used to sign in. Some codes are left.':
      'Kirish uchun tiklash kodi ishlatildi. Bir nechta kod qoldi.',
    'All your sessions were ended by {by}.': 'Barcha seanslaringiz {by} tomonidan tugatildi.',
    'All your sessions were ended.': 'Barcha seanslaringiz tugatildi.',
    'A computer': 'Kompyuter',
    'an alert': 'ogohlantirish',
    '{count} alerts were not acknowledged for some minutes, for example {what}.':
      "{count} ta ogohlantirish bir necha daqiqa davomida qabul qilinmadi, masalan, {what}.",
    'An alert was not acknowledged for some minutes: {what}.':
      'Ogohlantirish bir necha daqiqa davomida qabul qilinmadi: {what}.',
    '{count} alerts were not acknowledged for {minutes} minutes, for example {what}.':
      "{count} ta ogohlantirish {minutes} daqiqa davomida qabul qilinmadi, masalan, {what}.",
    'An alert was not acknowledged for {minutes} minutes: {what}.':
      'Ogohlantirish {minutes} daqiqa davomida qabul qilinmadi: {what}.',
    'Notice.': 'Bildirishnoma.',
    'Notifications, {count} unread': "Bildirishnomalar, {count} ta o'qilmagan",
    'Mark all read': "Hammasini o'qilgan deb belgilash",
    'No notices.': "Bildirishnomalar yo'q.",
    '1 new alert': '1 ta yangi ogohlantirish',
    '{count} new alerts': '{count} ta yangi ogohlantirish',

    // Line chart, logo
    Legend: 'Izoh',
    'Show as table': "Jadval ko'rinishida",
    Day: 'Kun',
    Console: 'Konsol',

    // Policy and group texts
    Firewall: 'Tarmoqlararo ekran',
    'Screen lock': 'Ekranni qulflash',
    'Not managed': 'Boshqarilmaydi',
    On: 'Yoqilgan',
    'After {count} min': '{count} daqiqadan keyin',
    'Firewall on': 'Tarmoqlararo ekran yoqilgan',
    'Screen lock after {count} min': 'Ekran {count} daqiqadan keyin qulflanadi',
    'No settings': "Sozlamalar yo'q",
    'Enter a name.': 'Nomini kiriting.',
    'Remove the spaces at the start or end.': "Boshidagi yoki oxiridagi bo'sh joylarni olib tashlang.",
    'The name can have at most 100 characters.': "Nom ko'pi bilan 100 ta belgidan iborat bo'lishi mumkin.",
    'The name cannot contain control characters.': "Nomda boshqaruv belgilari bo'lishi mumkin emas.",
    'Enter whole minutes from 1 to 60, or leave empty.': "1 dan 60 gacha butun daqiqalarni kiriting yoki bo'sh qoldiring.",
  },
  ru: {
    Loading: 'Загрузка',
    'Could not load': 'Не удалось загрузить',
    'Try again': 'Повторить',
    Pages: 'Страницы',
    Previous: 'Назад',
    'Page {page}': 'Страница {page}',
    "Next": "Далее",
    Notifications: 'Уведомления',
    'Dismiss notification': 'Закрыть уведомление',

    'Enter the 6-digit code from your authenticator app.': 'Введите 6-значный код из приложения-аутентификатора.',
    'Confirm it is you': 'Подтвердите, что это вы',
    'This action needs a recent second-factor check. Enter the current code from your authenticator app.':
      'Для этого действия нужна недавняя проверка второго фактора. Введите текущий код из приложения-аутентификатора.',
    'Authenticator code': 'Код аутентификатора',
    Cancel: 'Отмена',
    'Checking…': 'Проверка…',
    Confirm: 'Подтвердить',

    'No contact for more than 30 days': 'Нет связи более 30 дней',
    Stale: 'Устарело',

    'No audit records for this device': 'Для этого устройства нет записей аудита',
    'No audit records for this policy': 'Для этой политики нет записей аудита',
    'No audit records for this {subject}': 'Нет записей аудита для объекта «{subject}»',
    'Audit trail': 'История аудита',
    'Loading audit records': 'Загрузка записей аудита',
    Time: 'Время',
    Action: 'Действие',
    Actor: 'Исполнитель',
    Result: 'Результат',
    'Audit chain value': 'Значение цепочки аудита',
    'Loading the audit chain value': 'Загрузка значения цепочки аудита',
    'Every record is linked to the one before. Copy this value now and then and keep it outside ClassGuard: if an older record is ever changed or removed, the value will no longer match.':
      'Каждая запись связана с предыдущей. Время от времени копируйте это значение и храните его вне ClassGuard: если старую запись изменят или удалят, значение перестанет совпадать.',
    Position: 'Позиция',
    'newest record {time}': 'последняя запись {time}',
    'Copy value': 'Скопировать значение',
    'Copied.': 'Скопировано.',
    'The daily check has not run in the last two days.': 'Ежедневная проверка не выполнялась последние два дня.',
    'The last check found a problem in the audit records.': 'Последняя проверка обнаружила проблему в записях аудита.',
    'Chain values are not saved outside the database (classguard.audit.anchor-directory).':
      'Значения цепочки не сохраняются вне базы данных (classguard.audit.anchor-directory).',
    'The last save of chain values outside the database failed.':
      'Последнее сохранение значений цепочки вне базы данных завершилось ошибкой.',
    'Audit chain check': 'Проверка цепочки аудита',
    'Loading the audit check': 'Загрузка проверки аудита',
    'Last check {time}:': 'Последняя проверка {time}:',
    passed: 'пройдена',
    failed: 'не пройдена',
    '{chains} chains, {records} records, {compared} outside values compared':
      'цепочек: {chains}, записей: {records}, сверено внешних значений: {compared}',
    'No check has run yet.': 'Проверка ещё не выполнялась.',
    'Last outside save: {time}': 'Последнее внешнее сохранение: {time}',
    never: 'никогда',
    'Problems found': 'Найденные проблемы',

    'QR code of the setup key for an authenticator app': 'QR-код ключа настройки для приложения-аутентификатора',
    'Scan it with the authenticator app, or enter the key below.': 'Отсканируйте его приложением-аутентификатором или введите ключ ниже.',
    // Delayed second reset (FR-IAM-009/4)
    'The second factor reset of {name} waits until {time}, because the password was reset in the last 7 days.':
      'Сброс второго фактора {name} ждёт до {time}, потому что пароль сбрасывали за последние 7 дней.',
    'This password works only from {time}: the second factor was reset in the last 7 days, so the reset waits 24 hours and the user and every owner can stop it. Their sessions ended now.':
      'Этот пароль начнёт действовать только с {time}: второй фактор сбрасывали за последние 7 дней, поэтому сброс ждёт 24 часа, и пользователь и каждый владелец могут его остановить. Сеансы пользователя уже завершены.',
    'The waiting reset is stopped.': 'Ожидающий сброс остановлен.',
    'An administrator': 'Администратор',
    '{by} reset your password soon after your second factor. The new password works from {time}. If you did not ask for this, stop it now.':
      '{by} сбросил(а) ваш пароль вскоре после второго фактора. Новый пароль действует с {time}. Если вы об этом не просили, остановите сброс сейчас.',
    '{by} reset your second factor soon after your password. It takes effect at {time}. If you did not ask for this, stop it now.':
      '{by} сбросил(а) ваш второй фактор вскоре после пароля. Сброс вступит в силу в {time}. Если вы об этом не просили, остановите его сейчас.',
    'The password reset of {name} waits until {time}, because the second factor was reset in the last 7 days. The user and every owner were told.':
      'Сброс пароля {name} ждёт до {time}, потому что второй фактор сбрасывали за последние 7 дней. Пользователь и каждый владелец уведомлены.',
    'The second factor reset of {name} waits until {time}, because the password was reset in the last 7 days. The user and every owner were told.':
      'Сброс второго фактора {name} ждёт до {time}, потому что пароль сбрасывали за последние 7 дней. Пользователь и каждый владелец уведомлены.',
    'Stop the reset': 'Остановить сброс',
    '{by} reset the second factor of {email} soon after its password. It takes effect at {time} unless the user or an owner stops it.':
      '{by} сбросил(а) второй фактор {email} вскоре после пароля. Сброс вступит в силу в {time}, если пользователь или владелец его не остановит.',
    '{by} reset the password of {email} soon after its second factor. It takes effect at {time} unless the user or an owner stops it.':
      '{by} сбросил(а) пароль {email} вскоре после второго фактора. Сброс вступит в силу в {time}, если пользователь или владелец его не остановит.',
    '{by} stopped the waiting reset of {email}.': '{by} остановил(а) ожидающий сброс {email}.',
    // E-mail verification (D-243)
    'We sent a 6-digit code to {email}. It may take a minute to arrive.':
      'Мы отправили 6-значный код на {email}. Он может прийти в течение минуты.',
    'A code was sent less than a minute ago. Wait a little, then ask again.':
      'Код был отправлен меньше минуты назад. Подождите немного и запросите снова.',
    'The code could not be sent. Try again later.': 'Не удалось отправить код. Попробуйте позже.',
    'Your e-mail address is confirmed.': 'Ваш адрес электронной почты подтверждён.',
    'The code is not right. Check the latest e-mail and try again.':
      'Код неверный. Проверьте последнее письмо и попробуйте снова.',
    'The code has expired or was entered wrong too often. Ask for a new one.':
      'Срок кода истёк или он слишком много раз введён неверно. Запросите новый.',
    'The code could not be checked. Try again later.': 'Не удалось проверить код. Попробуйте позже.',
    'Confirm your e-mail address {email}: enter the code we e-mailed to it.':
      'Подтвердите адрес электронной почты {email}: введите код, который мы на него отправили.',
    'Confirmation code': 'Код подтверждения',
    'Send a new code': 'Отправить новый код',
    Later: 'Позже',
    Confirmed: 'Подтверждён',
    'Not confirmed': 'Не подтверждён',
    'e-mail confirmed': 'почта подтверждена',
    'e-mail not confirmed': 'почта не подтверждена',
    'E-mail address confirmed': 'Адрес электронной почты подтверждён',
    unknown: 'неизвестно',
    'Unusual sign-in of {email} from a new browser ({browser}) and a new network ({network}).':
      'Необычный вход в учётную запись {email} из нового браузера ({browser}) и новой сети ({network}).',
    'Unusual sign-in of {email} from a new browser and a new network ({network}).':
      'Необычный вход в учётную запись {email} из нового браузера и новой сети ({network}).',
    'Unusual sign-in from a new browser ({browser}) and a new network ({network}).':
      'Необычный вход из нового браузера ({browser}) и новой сети ({network}).',
    'Unusual sign-in from a new browser and a new network ({network}).':
      'Необычный вход из нового браузера и новой сети ({network}).',
    'Your password was reset with a reset link.': 'Ваш пароль сброшен по ссылке для сброса.',
    'Your password was changed.': 'Ваш пароль изменён.',
    'Your second factor was reset by {by}. You set up a new one at sign-in.':
      'Ваш второй фактор сбросил(а) {by}. Настройте новый при входе.',
    'Your second factor was reset. You set up a new one at sign-in.':
      'Ваш второй фактор сброшен. Настройте новый при входе.',
    'A recovery code was used to sign in. {count} codes are left.': [
      'Для входа использован код восстановления. Остался {count} код.',
      'Для входа использован код восстановления. Осталось {count} кода.',
      'Для входа использован код восстановления. Осталось {count} кодов.',
    ],
    'A recovery code was used to sign in. Some codes are left.':
      'Для входа использован код восстановления. Осталось несколько кодов.',
    'All your sessions were ended by {by}.': 'Все ваши сеансы завершил(а) {by}.',
    'All your sessions were ended.': 'Все ваши сеансы завершены.',
    'A computer': 'Компьютер',
    'an alert': 'оповещение',
    '{count} alerts were not acknowledged for some minutes, for example {what}.': [
      '{count} оповещение не подтверждено в течение нескольких минут, например {what}.',
      '{count} оповещения не подтверждены в течение нескольких минут, например {what}.',
      '{count} оповещений не подтверждено в течение нескольких минут, например {what}.',
    ],
    'An alert was not acknowledged for some minutes: {what}.':
      'Оповещение не подтверждено в течение нескольких минут: {what}.',
    '{count} alerts were not acknowledged for {minutes} minutes, for example {what}.': [
      '{count} оповещение не подтверждено в течение {minutes} мин, например {what}.',
      '{count} оповещения не подтверждены в течение {minutes} мин, например {what}.',
      '{count} оповещений не подтверждено в течение {minutes} мин, например {what}.',
    ],
    'An alert was not acknowledged for {minutes} minutes: {what}.':
      'Оповещение не подтверждено в течение {minutes} мин: {what}.',
    'Notice.': 'Уведомление.',
    'Notifications, {count} unread': [
      'Уведомления, {count} непрочитанное',
      'Уведомления, {count} непрочитанных',
      'Уведомления, {count} непрочитанных',
    ],
    'Mark all read': 'Отметить все как прочитанные',
    'No notices.': 'Уведомлений нет.',
    '1 new alert': '1 новое оповещение',
    '{count} new alerts': ['{count} новое оповещение', '{count} новых оповещения', '{count} новых оповещений'],

    Legend: 'Легенда',
    'Show as table': 'Показать в виде таблицы',
    Day: 'День',
    Console: 'Консоль',

    Firewall: 'Брандмауэр',
    'Screen lock': 'Блокировка экрана',
    'Not managed': 'Не управляется',
    On: 'Включён',
    'After {count} min': 'Через {count} мин',
    'Firewall on': 'Брандмауэр включён',
    'Screen lock after {count} min': 'Блокировка экрана через {count} мин',
    'No settings': 'Нет настроек',
    'Enter a name.': 'Введите название.',
    'Remove the spaces at the start or end.': 'Уберите пробелы в начале или в конце.',
    'The name can have at most 100 characters.': 'Название может содержать не более 100 символов.',
    'The name cannot contain control characters.': 'Название не может содержать управляющие символы.',
    'Enter whole minutes from 1 to 60, or leave empty.': 'Введите целое число минут от 1 до 60 или оставьте поле пустым.',
  },
};

export default part;
