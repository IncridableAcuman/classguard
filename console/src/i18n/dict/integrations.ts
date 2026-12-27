import type { Part } from '../types';

/** Integrations and API tokens, the first own password, organization features and the maintenance banner. */
const part: Part = {
  uz: {
    // Integrations page
    'Connect other programs to ClassGuard: read data through the REST API with a token.':
      "Boshqa dasturlarni ClassGuard'ga ulang: ma'lumotlarni token bilan REST API orqali o'qing.",
    'API tokens': 'API tokenlari',
    'A token reads only (GET requests), reaches the whole organization with the permissions chosen for it, and ends at its expiry or when it is revoked. Send it as {header}.':
      "Token faqat o'qiydi (GET so'rovlari), unga tanlangan ruxsatlar bilan butun tashkilotga kira oladi va muddati tugaganda yoki bekor qilinganda ishlamay qoladi. Uni {header} sifatida yuboring.",
    'Loading API tokens': 'API tokenlari yuklanmoqda',
    'No API tokens yet': "Hali API tokenlari yo'q",
    'Tokens you create appear here; their values never do.':
      "Siz yaratgan tokenlar shu yerda ko'rinadi; ularning qiymatlari hech qachon ko'rinmaydi.",
    Permissions: 'Ruxsatlar',
    'Last used': 'Oxirgi foydalanish',
    Revoke: 'Bekor qilish',
    'Revoke token {name}': '{name} tokenini bekor qilish',
    'Computers (read)': "Kompyuterlar (o'qish)",
    'Policies and website rules (read)': "Siyosatlar va sayt qoidalari (o'qish)",
    'Audit log and security events (read)': "Audit jurnali va xavfsizlik hodisalari (o'qish)",
    'Report and audit exports': 'Hisobot va audit eksporti',
    'Enter a whole number of days from 1 to 366.': '1 dan 366 gacha butun kunlar sonini kiriting.',
    'Choose at least one permission.': 'Kamida bitta ruxsatni tanlang.',
    'This organization already has 20 active tokens. Revoke one first.':
      'Bu tashkilotda allaqachon 20 ta faol token bor. Avval bittasini bekor qiling.',
    'You hold none of the permissions a token can be given.': "Sizda tokenga berilishi mumkin bo'lgan ruxsatlarning birortasi ham yo'q.",
    'Create API token': 'API token yaratish',
    'For example: Power BI report': 'Masalan: Power BI hisoboti',
    'Valid for (days)': 'Amal qilish muddati (kun)',
    'Create token': 'Token yaratish',
    'New API token “{name}”': '“{name}” nomli yangi API tokeni',
    "Copy this token now. It is shown only this once; ClassGuard stores only a fingerprint. Whoever has it can read this organization's data with its permissions until {time} or until it is revoked.":
      "Bu tokenni hozir nusxalang. U faqat shu bir marta ko'rsatiladi; ClassGuard faqat uning izini saqlaydi. Kimda u bo'lsa, {time} gacha yoki bekor qilinguncha tashkilot ma'lumotlarini uning ruxsatlari bilan o'qiy oladi.",
    'Token value': 'Token qiymati',
    'Copy token': 'Tokenni nusxalash',
    'Token revoked. Programs using it are refused from now on.':
      'Token bekor qilindi. Endi undan foydalanadigan dasturlar rad etiladi.',
    'Revoke API token': 'API tokenni bekor qilish',
    'Revoke the token {name}? Every program that uses it is refused at once. This cannot be undone.':
      "{name} tokeni bekor qilinsinmi? Undan foydalanadigan barcha dasturlar darhol rad etiladi. Buni qaytarib bo'lmaydi.",
    'Revoking…': 'Bekor qilinmoqda…',
    'Revoke token': 'Tokenni bekor qilish',
    'API reference': "API ma'lumotnomasi",
    'Every route is under {v1} and every answer carries {version}. A change that breaks callers gets {v2}; {v1} then stays at least 12 months and announces its end with the {deprecation} and {sunset} headers.':
      "Barcha yo'llar {v1} ostida va har bir javobda {version} bor. Moslikni buzadigan o'zgarish {v2} ga o'tadi; shundan keyin {v1} kamida 12 oy ishlaydi va tugashini {deprecation} hamda {sunset} sarlavhalari bilan e'lon qiladi.",
    'Show the API reference': "API ma'lumotnomasini ko'rsatish",
    'Loading the API reference': "API ma'lumotnomasi yuklanmoqda",
    'Filter routes': "Yo'llarni filtrlash",
    'For example: devices': 'Masalan: devices',
    '{count} routes': "{count} ta yo'l",
    'API routes': "API yo'llari",
    Method: 'Metod',
    Path: "Yo'l",

    // First own password
    'Enter the one-time password and your new password.': 'Bir martalik parolni va yangi parolingizni kiriting.',
    'Choose a password that differs from the one-time password.': 'Bir martalik paroldan farq qiladigan parol tanlang.',
    'The one-time password is wrong.': "Bir martalik parol noto'g'ri.",
    'The server refused the new password: it is too short, too long, too common or equals the one-time password.':
      "Server yangi parolni rad etdi: u juda qisqa, juda uzun, juda keng tarqalgan yoki bir martalik parol bilan bir xil.",
    'Choose your own password': "O'z parolingizni tanlang",
    '{name}, you signed in with a one-time password from your administrator. Set your own password to open the console.':
      "{name}, siz administrator bergan bir martalik parol bilan kirdingiz. Konsolni ochish uchun o'z parolingizni o'rnating.",
    'You signed in with a one-time password from your administrator. Set your own password to open the console.':
      "Siz administrator bergan bir martalik parol bilan kirdingiz. Konsolni ochish uchun o'z parolingizni o'rnating.",
    'Only you will know the new password. You can change it again any time on your profile page.':
      "Yangi parolni faqat siz bilasiz. Uni istalgan vaqtda profil sahifangizda yana o'zgartirishingiz mumkin.",
    'One-time password': 'Bir martalik parol',
    'At least 12 characters and not a common password.': "Kamida 12 ta belgi; keng tarqalgan parol bo'lmasligi kerak.",
    'Save and open the console': 'Saqlash va konsolni ochish',

    // Organization features
    '{feature}: on for {name}.': '{feature}: {name} uchun yoqildi.',
    '{feature}: off for {name}.': "{feature}: {name} uchun o'chirildi.",
    'Features of {name}': '{name} imkoniyatlari',
    'Loading features': 'Imkoniyatlar yuklanmoqda',
    Features: 'Imkoniyatlar',
    Close: 'Yopish',

    // Maintenance banner
    'Maintenance since {time}.': "{time} dan beri texnik xizmat ko'rsatilmoqda.",
    'You can look at everything, but changes are not possible until it ends.':
      "Hamma narsani ko'rishingiz mumkin, lekin u tugaguncha o'zgartirib bo'lmaydi.",
  },
  ru: {
    // Integrations page
    'Connect other programs to ClassGuard: read data through the REST API with a token.':
      'Подключайте другие программы к ClassGuard: читайте данные через REST API с помощью токена.',
    'API tokens': 'API-токены',
    'A token reads only (GET requests), reaches the whole organization with the permissions chosen for it, and ends at its expiry or when it is revoked. Send it as {header}.':
      'Токен только читает (запросы GET), имеет доступ ко всей организации с выбранными для него правами и перестаёт действовать по истечении срока или после отзыва. Передавайте его как {header}.',
    'Loading API tokens': 'Загрузка API-токенов',
    'No API tokens yet': 'API-токенов пока нет',
    'Tokens you create appear here; their values never do.':
      'Созданные токены появятся здесь, но их значения не показываются никогда.',
    Permissions: 'Права',
    'Last used': 'Последнее использование',
    Revoke: 'Отозвать',
    'Revoke token {name}': 'Отозвать токен {name}',
    'Computers (read)': 'Компьютеры (чтение)',
    'Policies and website rules (read)': 'Политики и правила для сайтов (чтение)',
    'Audit log and security events (read)': 'Журнал аудита и события безопасности (чтение)',
    'Report and audit exports': 'Экспорт отчётов и аудита',
    'Enter a whole number of days from 1 to 366.': 'Введите целое число дней от 1 до 366.',
    'Choose at least one permission.': 'Выберите хотя бы одно право.',
    'This organization already has 20 active tokens. Revoke one first.':
      'У этой организации уже 20 активных токенов. Сначала отзовите один из них.',
    'You hold none of the permissions a token can be given.': 'У вас нет ни одного права, которое можно дать токену.',
    'Create API token': 'Создать API-токен',
    'For example: Power BI report': 'Например: отчёт Power BI',
    'Valid for (days)': 'Срок действия (дней)',
    'Create token': 'Создать токен',
    'New API token “{name}”': 'Новый API-токен «{name}»',
    "Copy this token now. It is shown only this once; ClassGuard stores only a fingerprint. Whoever has it can read this organization's data with its permissions until {time} or until it is revoked.":
      'Скопируйте токен сейчас. Он показывается только один раз; ClassGuard хранит только его отпечаток. Любой, у кого он есть, может читать данные организации с его правами до {time} или до его отзыва.',
    'Token value': 'Значение токена',
    'Copy token': 'Скопировать токен',
    'Token revoked. Programs using it are refused from now on.':
      'Токен отозван. Программы, которые его используют, теперь получают отказ.',
    'Revoke API token': 'Отозвать API-токен',
    'Revoke the token {name}? Every program that uses it is refused at once. This cannot be undone.':
      'Отозвать токен {name}? Все программы, которые его используют, сразу получат отказ. Это действие нельзя отменить.',
    'Revoking…': 'Отзыв…',
    'Revoke token': 'Отозвать токен',
    'API reference': 'Справочник API',
    'Every route is under {v1} and every answer carries {version}. A change that breaks callers gets {v2}; {v1} then stays at least 12 months and announces its end with the {deprecation} and {sunset} headers.':
      'Все маршруты начинаются с {v1}, и каждый ответ содержит {version}. Несовместимое изменение получает {v2}; после этого {v1} работает ещё не менее 12 месяцев и сообщает о своём завершении заголовками {deprecation} и {sunset}.',
    'Show the API reference': 'Показать справочник API',
    'Loading the API reference': 'Загрузка справочника API',
    'Filter routes': 'Фильтр маршрутов',
    'For example: devices': 'Например: devices',
    '{count} routes': ['{count} маршрут', '{count} маршрута', '{count} маршрутов'],
    'API routes': 'Маршруты API',
    Method: 'Метод',
    Path: 'Путь',

    // First own password
    'Enter the one-time password and your new password.': 'Введите одноразовый пароль и новый пароль.',
    'Choose a password that differs from the one-time password.': 'Выберите пароль, который отличается от одноразового.',
    'The one-time password is wrong.': 'Неверный одноразовый пароль.',
    'The server refused the new password: it is too short, too long, too common or equals the one-time password.':
      'Сервер отклонил новый пароль: он слишком короткий, слишком длинный, слишком распространённый или совпадает с одноразовым.',
    'Choose your own password': 'Задайте свой пароль',
    '{name}, you signed in with a one-time password from your administrator. Set your own password to open the console.':
      '{name}, вы вошли с одноразовым паролем от администратора. Задайте свой пароль, чтобы открыть консоль.',
    'You signed in with a one-time password from your administrator. Set your own password to open the console.':
      'Вы вошли с одноразовым паролем от администратора. Задайте свой пароль, чтобы открыть консоль.',
    'Only you will know the new password. You can change it again any time on your profile page.':
      'Новый пароль будете знать только вы. Его можно сменить в любое время на странице профиля.',
    'One-time password': 'Одноразовый пароль',
    'At least 12 characters and not a common password.': 'Не менее 12 символов; пароль не должен быть распространённым.',
    'Save and open the console': 'Сохранить и открыть консоль',

    // Organization features
    '{feature}: on for {name}.': '{feature}: включено для {name}.',
    '{feature}: off for {name}.': '{feature}: выключено для {name}.',
    'Features of {name}': 'Возможности: {name}',
    'Loading features': 'Загрузка возможностей',
    Features: 'Возможности',
    Close: 'Закрыть',

    // Maintenance banner
    'Maintenance since {time}.': 'Техническое обслуживание с {time}.',
    'You can look at everything, but changes are not possible until it ends.':
      'Просматривать можно всё, но вносить изменения нельзя до его окончания.',
  },
};

export default part;
