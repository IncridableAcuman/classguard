import type { Part } from '../types';

/** Sign-in, second factor, recovery codes, profile and work details (SignInPage, SecondStepForm, ProfilePage, WorkDetailsForm). */
const part: Part = {
  uz: {
    // Sign-in
    'Enter your e-mail address and your password.': 'Elektron pochta manzilingiz va parolingizni kiriting.',
    'Enter the organization sign-in name, your e-mail address and your password.':
      'Tashkilotning kirish nomi, elektron pochta manzilingiz va parolingizni kiriting.',
    'Sign-in refused. Check the e-mail address and password.':
      "Kirish rad etildi. Elektron pochta manzili va parolni tekshiring.",
    'Sign-in refused. Check the sign-in name, e-mail address and password.':
      'Kirish rad etildi. Kirish nomi, elektron pochta manzili va parolni tekshiring.',
    'Calm, focused classrooms on every school computer.': "Har bir maktab kompyuterida tinch va diqqatli dars muhiti.",
    'Manage devices, rooms, website rules and lesson timetables of your organization from one console.':
      "Tashkilotingizning qurilmalari, xonalari, sayt qoidalari va dars jadvallarini bitta konsoldan boshqaring.",
    'Every computer and its connection at a glance': "Har bir kompyuter va uning ulanishi bir qarashda",
    'Website rules that follow the lesson timetable': "Dars jadvaliga moslashadigan sayt qoidalari",
    'Every change recorded in the audit trail': "Har bir o'zgarish audit jurnalida qayd etiladi",
    'Operator sign-in': 'Operator sifatida kirish',
    'Sign in': 'Kirish',
    'Sign in to manage the ClassGuard platform.': 'ClassGuard platformasini boshqarish uchun tizimga kiring.',
    "Welcome back. Sign in to your organization's console.": "Xush kelibsiz. Tashkilotingiz konsoliga kiring.",
    'Your session has ended. Sign in again to continue.': 'Seansingiz tugadi. Davom etish uchun qayta kiring.',
    'Organization sign-in name': 'Tashkilotning kirish nomi',
    'E-mail address': 'Elektron pochta manzili',
    Password: 'Parol',
    'Signing in…': 'Kirilmoqda…',
    'Protected connection. Your password is sent only once and never stored in the browser.':
      "Himoyalangan ulanish. Parolingiz faqat bir marta yuboriladi va brauzerda saqlanmaydi.",
    'Sign in to an organization instead': 'Tashkilotga kirish',
    'Platform operator sign-in': 'Platforma operatori sifatida kirish',
    'Back to the ClassGuard website': "ClassGuard saytiga qaytish",

    // Second factor
    'The sign-in step has ended (5 minutes or too many wrong codes). Sign in again.':
      "Kirish bosqichi tugadi (5 daqiqa o'tdi yoki noto'g'ri kodlar juda ko'p). Qayta kiring.",
    'Enter the 6-digit code from your authenticator app or one recovery code.':
      "Autentifikator ilovasidagi 6 xonali kodni yoki bitta tiklash kodini kiriting.",
    'Set up your authenticator': 'Autentifikatorni sozlang',
    'Second factor': 'Ikkinchi bosqich',
    'ClassGuard needs a second factor for every account. Add this key to an authenticator app (for example Google Authenticator, Microsoft Authenticator or Aegis), then enter the 6-digit code it shows.':
      "ClassGuard har bir hisob uchun ikkinchi bosqichni talab qiladi. Ushbu kalitni autentifikator ilovasiga (masalan, Google Authenticator, Microsoft Authenticator yoki Aegis) qo'shing, so'ng u ko'rsatgan 6 xonali kodni kiriting.",
    'Setup key': 'Sozlash kaliti',
    'Copy key': 'Kalitni nusxalash',
    'Open in authenticator app': 'Autentifikator ilovasida ochish',
    'Choose "time-based", 6 digits, every 30 seconds. Keep this key secret; it is shown only now.':
      "\"Vaqtga asoslangan\" turini, 6 xonali kodni va 30 soniyalik davrni tanlang. Kalitni sir saqlang: u faqat hozir ko'rsatiladi.",
    'Preparing a new key…': 'Yangi kalit tayyorlanmoqda…',
    'Enter the current code from your authenticator app. Without your phone, enter one of your recovery codes; each works only once.':
      "Autentifikator ilovasidagi joriy kodni kiriting. Telefoningiz yo'q bo'lsa, tiklash kodlaringizdan birini kiriting; har biri faqat bir marta ishlaydi.",
    'Code from the app': 'Ilovadagi kod',
    'Code or recovery code': 'Kod yoki tiklash kodi',
    'Confirm and sign in': 'Tasdiqlash va kirish',
    'Back to password': 'Parolga qaytish',
    'Save your recovery codes': 'Tiklash kodlaringizni saqlang',
    'If you lose your phone, each of these codes signs you in once. They are shown only now; store them somewhere safe.':
      "Telefoningizni yo'qotsangiz, bu kodlarning har biri bilan bir marta kirish mumkin. Ular faqat hozir ko'rsatiladi; ularni xavfsiz joyda saqlang.",
    'Recovery codes': 'Tiklash kodlari',
    'Copy all': 'Hammasini nusxalash',
    Download: 'Yuklab olish',
    'I have saved these codes.': 'Bu kodlarni saqladim.',
    'Continue to the console': "Konsolga o'tish",
    'Recovery codes can be replaced later in your profile.': "Tiklash kodlarini keyinroq profilingizda almashtirish mumkin.",
    Copied: 'Nusxalandi',

    // Profile
    'Platform Operator': 'Platforma operatori',
    'Signed in': 'Tizimga kirdi',
    'Sign-in failed': 'Kirish muvaffaqiyatsiz',
    'Sign-in paused after failures': "Xatolardan so'ng kirish to'xtatildi",
    'Signed out': 'Tizimdan chiqdi',
    'Session ended': 'Seans tugadi',
    'Signed out everywhere by an administrator': 'Administrator barcha seanslarni tugatdi',
    'Remembered browser forgotten': 'Eslab qolingan brauzer unutildi',
    'Unusual sign-in': "G'ayrioddiy kirish",
    'Whole organization': 'Butun tashkilot',
    '{count} places': '{count} ta joy',
    'Your account, your password and where you are signed in.': "Hisobingiz, parolingiz va qayerda tizimga kirganingiz.",
    'Works in': 'Ish joyi',
    'This session ends': 'Bu seans tugaydi',
    Coming: 'Tez orada',
    'A code from an authenticator app at sign-in. Registering it, new recovery codes and its state appear here once the server offers them.':
      "Kirishda autentifikator ilovasidagi kod. Uni ro'yxatdan o'tkazish, yangi tiklash kodlari va holati server ularni taklif qilganda shu yerda paydo bo'ladi.",
    'Not available in this version yet.': 'Bu versiyada hali mavjud emas.',
    'Work details': "Ish ma'lumotlari",
    'Shown to your colleagues in the employee directory.': "Xodimlar ro'yxatida hamkasblaringizga ko'rsatiladi.",
    'Loading work details': "Ish ma'lumotlari yuklanmoqda",
    'Work details saved.': "Ish ma'lumotlari saqlandi.",
    'Enter your current and your new password.': 'Joriy va yangi parolingizni kiriting.',
    'The new password needs 12 to 128 characters.': "Yangi parol 12 dan 128 tagacha belgidan iborat bo'lishi kerak.",
    'The two new passwords differ.': 'Ikki yangi parol bir xil emas.',
    'Password changed. Every session ended; sign in with the new password.':
      'Parol almashtirildi. Barcha seanslar tugadi; yangi parol bilan kiring.',
    'The current password is wrong.': "Joriy parol noto'g'ri.",
    'The server refused the new password: it is too short, too long or too common.':
      "Server yangi parolni rad etdi: u juda qisqa, juda uzun yoki juda keng tarqalgan.",
    'At least 12 characters and not a common password. All your sessions end.':
      "Kamida 12 ta belgi va keng tarqalgan parol bo'lmasligi kerak. Barcha seanslaringiz tugaydi.",
    'Change password': 'Parolni almashtirish',
    'Current password': 'Joriy parol',
    'New password': 'Yangi parol',
    'New password again': 'Yangi parol (takroran)',
    'Changing…': 'Almashtirilmoqda…',
    'Session ended.': 'Seans tugadi.',
    '1 other session ended.': 'Boshqa 1 ta seans tugadi.',
    '{count} other sessions ended.': 'Boshqa {count} ta seans tugadi.',
    'Where you are signed in': 'Qayerda tizimga kirgansiz',
    'End a session you do not recognize, then change your password.':
      "O'zingiz tanimagan seansni tugating, so'ng parolingizni almashtiring.",
    'Ending…': 'Tugatilmoqda…',
    'End all other sessions': 'Boshqa barcha seanslarni tugatish',
    'Loading sessions': 'Seanslar yuklanmoqda',
    'Unknown browser': "Noma'lum brauzer",
    'This browser': 'Shu brauzer',
    '{address} · started {started} · last active {active}': '{address} · boshlangan: {started} · oxirgi faollik: {active}',
    'Address not recorded': 'Manzil qayd etilmagan',
    'Sign out of this browser': 'Shu brauzerdan chiqish',
    'End session in {browser}': 'Seansni tugatish: {browser}',
    'unknown browser': "noma'lum brauzer",
    End: 'Tugatish',
    'Sign-in history': 'Kirishlar tarixi',
    'Your last 100 sign-ins, sign-outs and refusals.': "Oxirgi 100 ta kirish, chiqish va rad etishlaringiz.",
    'Loading sign-in history': 'Kirishlar tarixi yuklanmoqda',
    'No sign-ins recorded': 'Kirishlar qayd etilmagan',
    'An unusual sign-in is recorded. If it was not you, change your password now.':
      "G'ayrioddiy kirish qayd etildi. Agar bu siz bo'lmasangiz, parolingizni hozir almashtiring.",
    Event: 'Hodisa',
    Address: 'Manzil',

    // Work details
    'Write the phone with digits, and if needed +, spaces, hyphens or brackets (5 to 32 characters).':
      "Telefonni raqamlar bilan, kerak bo'lsa +, bo'sh joy, chiziqcha yoki qavslar bilan yozing (5 dan 32 tagacha belgi).",
    'The server refused this phone number.': 'Server bu telefon raqamini rad etdi.',
    'The job title needs at most 100 characters and no line breaks.':
      "Lavozim ko'pi bilan 100 ta belgidan iborat bo'lishi va qator ko'chirishsiz yozilishi kerak.",
    'Job title': 'Lavozim',
    "For example: Informatika o'qituvchisi": "Masalan: Informatika o'qituvchisi",
    'Work phone': 'Ish telefoni',
    'Saving…': 'Saqlanmoqda…',
    'Save work details': "Ish ma'lumotlarini saqlash",
  },
  ru: {
    'Enter your e-mail address and your password.': 'Введите адрес электронной почты и пароль.',
    'Enter the organization sign-in name, your e-mail address and your password.':
      'Введите имя организации для входа, адрес электронной почты и пароль.',
    'Sign-in refused. Check the e-mail address and password.': 'Вход отклонён. Проверьте адрес электронной почты и пароль.',
    'Sign-in refused. Check the sign-in name, e-mail address and password.':
      'Вход отклонён. Проверьте имя для входа, адрес электронной почты и пароль.',
    'Calm, focused classrooms on every school computer.': 'Спокойные уроки без отвлечений на каждом школьном компьютере.',
    'Manage devices, rooms, website rules and lesson timetables of your organization from one console.':
      'Управляйте устройствами, кабинетами, правилами для сайтов и расписанием уроков организации из одной консоли.',
    'Every computer and its connection at a glance': 'Все компьютеры и их подключение — с первого взгляда',
    'Website rules that follow the lesson timetable': 'Правила для сайтов, которые работают по расписанию уроков',
    'Every change recorded in the audit trail': 'Каждое изменение записывается в журнал аудита',
    'Operator sign-in': 'Вход оператора',
    'Sign in': 'Войти',
    'Sign in to manage the ClassGuard platform.': 'Войдите, чтобы управлять платформой ClassGuard.',
    "Welcome back. Sign in to your organization's console.": 'С возвращением. Войдите в консоль вашей организации.',
    'Your session has ended. Sign in again to continue.': 'Сеанс завершён. Войдите снова, чтобы продолжить.',
    'Organization sign-in name': 'Имя организации для входа',
    'E-mail address': 'Адрес электронной почты',
    Password: 'Пароль',
    'Signing in…': 'Вход…',
    'Protected connection. Your password is sent only once and never stored in the browser.':
      'Защищённое соединение. Пароль отправляется только один раз и не сохраняется в браузере.',
    'Sign in to an organization instead': 'Войти в организацию',
    'Platform operator sign-in': 'Вход оператора платформы',
    'Back to the ClassGuard website': 'Вернуться на сайт ClassGuard',

    'The sign-in step has ended (5 minutes or too many wrong codes). Sign in again.':
      'Шаг входа завершён (прошло 5 минут или введено слишком много неверных кодов). Войдите снова.',
    'Enter the 6-digit code from your authenticator app or one recovery code.':
      'Введите 6-значный код из приложения-аутентификатора или один код восстановления.',
    'Set up your authenticator': 'Настройте аутентификатор',
    'Second factor': 'Второй фактор',
    'ClassGuard needs a second factor for every account. Add this key to an authenticator app (for example Google Authenticator, Microsoft Authenticator or Aegis), then enter the 6-digit code it shows.':
      'ClassGuard требует второй фактор для каждой учётной записи. Добавьте этот ключ в приложение-аутентификатор (например, Google Authenticator, Microsoft Authenticator или Aegis), затем введите показанный 6-значный код.',
    'Setup key': 'Ключ настройки',
    'Copy key': 'Скопировать ключ',
    'Open in authenticator app': 'Открыть в приложении-аутентификаторе',
    'Choose "time-based", 6 digits, every 30 seconds. Keep this key secret; it is shown only now.':
      'Выберите «по времени», 6 цифр, каждые 30 секунд. Храните ключ в секрете: он показывается только сейчас.',
    'Preparing a new key…': 'Подготовка нового ключа…',
    'Enter the current code from your authenticator app. Without your phone, enter one of your recovery codes; each works only once.':
      'Введите текущий код из приложения-аутентификатора. Если телефона нет под рукой, введите один из кодов восстановления; каждый действует только один раз.',
    'Code from the app': 'Код из приложения',
    'Code or recovery code': 'Код или код восстановления',
    'Confirm and sign in': 'Подтвердить и войти',
    'Back to password': 'Назад к паролю',
    'Save your recovery codes': 'Сохраните коды восстановления',
    'If you lose your phone, each of these codes signs you in once. They are shown only now; store them somewhere safe.':
      'Если вы потеряете телефон, каждый из этих кодов позволит войти один раз. Они показываются только сейчас; сохраните их в надёжном месте.',
    'Recovery codes': 'Коды восстановления',
    'Copy all': 'Скопировать все',
    Download: 'Скачать',
    'I have saved these codes.': 'Я сохранил(а) эти коды.',
    'Continue to the console': 'Перейти в консоль',
    'Recovery codes can be replaced later in your profile.': 'Коды восстановления можно заменить позже в профиле.',
    Copied: 'Скопировано',

    'Platform Operator': 'Оператор платформы',
    'Signed in': 'Вход выполнен',
    'Sign-in failed': 'Неудачный вход',
    'Sign-in paused after failures': 'Вход приостановлен после неудачных попыток',
    'Signed out': 'Выход выполнен',
    'Session ended': 'Сеанс завершён',
    'Signed out everywhere by an administrator': 'Администратор завершил все сеансы',
    'Remembered browser forgotten': 'Запомненный браузер забыт',
    'Unusual sign-in': 'Необычный вход',
    'Whole organization': 'Вся организация',
    '{count} places': ['{count} место', '{count} места', '{count} мест'],
    'Your account, your password and where you are signed in.': 'Ваша учётная запись, пароль и места, где выполнен вход.',
    'Works in': 'Место работы',
    'This session ends': 'Этот сеанс завершится',
    Coming: 'Скоро',
    'A code from an authenticator app at sign-in. Registering it, new recovery codes and its state appear here once the server offers them.':
      'Код из приложения-аутентификатора при входе. Его регистрация, новые коды восстановления и состояние появятся здесь, когда сервер начнёт их поддерживать.',
    'Not available in this version yet.': 'Пока недоступно в этой версии.',
    'Work details': 'Рабочие данные',
    'Shown to your colleagues in the employee directory.': 'Видны коллегам в справочнике сотрудников.',
    'Loading work details': 'Загрузка рабочих данных',
    'Work details saved.': 'Рабочие данные сохранены.',
    'Enter your current and your new password.': 'Введите текущий и новый пароль.',
    'The new password needs 12 to 128 characters.': 'Новый пароль должен содержать от 12 до 128 символов.',
    'The two new passwords differ.': 'Новые пароли не совпадают.',
    'Password changed. Every session ended; sign in with the new password.':
      'Пароль изменён. Все сеансы завершены; войдите с новым паролем.',
    'The current password is wrong.': 'Неверный текущий пароль.',
    'The server refused the new password: it is too short, too long or too common.':
      'Сервер отклонил новый пароль: он слишком короткий, слишком длинный или слишком распространённый.',
    'At least 12 characters and not a common password. All your sessions end.':
      'Не менее 12 символов, не распространённый пароль. Все ваши сеансы будут завершены.',
    'Change password': 'Изменить пароль',
    'Current password': 'Текущий пароль',
    'New password': 'Новый пароль',
    'New password again': 'Новый пароль ещё раз',
    'Changing…': 'Изменение…',
    'Session ended.': 'Сеанс завершён.',
    '1 other session ended.': 'Завершён 1 другой сеанс.',
    '{count} other sessions ended.': [
      'Завершён {count} другой сеанс.',
      'Завершено {count} других сеанса.',
      'Завершено {count} других сеансов.',
    ],
    'Where you are signed in': 'Где выполнен вход',
    'End a session you do not recognize, then change your password.':
      'Завершите незнакомый сеанс, затем измените пароль.',
    'Ending…': 'Завершение…',
    'End all other sessions': 'Завершить все другие сеансы',
    'Loading sessions': 'Загрузка сеансов',
    'Unknown browser': 'Неизвестный браузер',
    'This browser': 'Этот браузер',
    '{address} · started {started} · last active {active}': '{address} · начат {started} · последняя активность {active}',
    'Address not recorded': 'Адрес не записан',
    'Sign out of this browser': 'Выйти в этом браузере',
    'End session in {browser}': 'Завершить сеанс в {browser}',
    'unknown browser': 'неизвестном браузере',
    End: 'Завершить',
    'Sign-in history': 'История входов',
    'Your last 100 sign-ins, sign-outs and refusals.': 'Ваши последние 100 входов, выходов и отказов.',
    'Loading sign-in history': 'Загрузка истории входов',
    'No sign-ins recorded': 'Входы не записаны',
    'An unusual sign-in is recorded. If it was not you, change your password now.':
      'Записан необычный вход. Если это были не вы, немедленно измените пароль.',
    Event: 'Событие',
    Address: 'Адрес',

    'Write the phone with digits, and if needed +, spaces, hyphens or brackets (5 to 32 characters).':
      'Укажите телефон цифрами, при необходимости с +, пробелами, дефисами или скобками (от 5 до 32 символов).',
    'The server refused this phone number.': 'Сервер отклонил этот номер телефона.',
    'The job title needs at most 100 characters and no line breaks.':
      'Должность — не более 100 символов, без переносов строк.',
    'Job title': 'Должность',
    "For example: Informatika o'qituvchisi": 'Например: учитель информатики',
    'Work phone': 'Рабочий телефон',
    'Saving…': 'Сохранение…',
    'Save work details': 'Сохранить рабочие данные',
  },
};

export default part;
