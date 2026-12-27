import type { Part } from '../types';

/** API documentation on the Integrations page: the guide for other programs and the route details (map 18.8). */
const part: Part = {
  uz: {
    'Getting started with the API': 'API bilan ishlashni boshlash',
    'Create a token above and give it only the permissions the program needs. Copy the value: it is shown once.':
      "Yuqorida token yarating va unga faqat dasturga kerakli ruxsatlarni bering. Qiymatini nusxalab oling: u faqat bir marta ko'rsatiladi.",
    'Send the token in the {header} header of every request:': "Tokenni har bir so'rovning {header} sarlavhasida yuboring:",
    'Lists come in pages: send {next} of an answer as {cursor} to read the next page, and {limit} for the page size.':
      "Ro'yxatlar sahifalab beriladi: keyingi sahifani o'qish uchun javobdagi {next} qiymatini {cursor} sifatida yuboring, sahifa hajmi uchun esa {limit}.",
    'A token only reads. In the reference below, routes marked "Token" accept it, and each route names the permission it needs.':
      "Token faqat o'qiydi. Quyidagi ma'lumotnomada \"Token\" belgisi qo'yilgan yo'llar uni qabul qiladi, har bir yo'l o'ziga kerakli ruxsatni ko'rsatadi.",
    'Every error answer is JSON with {code} and {message}; give {requestId} when you ask for help.':
      "Har bir xato javobi {code} va {message} maydonli JSON bo'ladi; yordam so'raganingizda {requestId} ni ayting.",
    'Common errors': "Ko'p uchraydigan xatolar",
    Status: 'Holat',
    Code: 'Kod',
    Meaning: "Ma'nosi",
    'The token is unknown, revoked or expired.': "Token noma'lum, bekor qilingan yoki muddati tugagan.",
    'Tokens cannot call this route: they only read, never change.':
      "Bu yo'lni token bilan chaqirib bo'lmaydi: tokenlar faqat o'qiydi, hech narsani o'zgartirmaydi.",
    'The token was not given the permission this route needs.': "Tokenga bu yo'l uchun kerakli ruxsat berilmagan.",
    'A value is wrong; field names it.': "Qiymatlardan biri noto'g'ri; field uni ko'rsatadi.",
    'More than 300 requests in a minute; wait the seconds in Retry-After.':
      "Bir daqiqada 300 dan ortiq so'rov; Retry-After sarlavhasidagi soniyalar o'tguncha kuting.",
    'one of {values}': 'quyidagilardan biri: {values}',
    'array of {type}': '{type} massivi',
    'Needs the permission {permission}': '{permission} ruxsati kerak',
    'Any signed-in user': 'Tizimga kirgan har qanday foydalanuvchi',
    'No sign-in': 'Tizimga kirish shart emas',
    'Only the agent on a computer': 'Faqat kompyuterdagi agent',
    'the whole organization': 'butun tashkilot',
    'a fresh verification': 'qayta tasdiqlash',
    'also needs': "qo'shimcha talab:",
    'An API token may call it': 'API token bilan chaqirish mumkin',
    'Not for API tokens': 'API tokenlar uchun emas',
    Parameters: 'Parametrlar',
    'Request fields (JSON)': "So'rov maydonlari (JSON)",
    Answers: 'Javoblar',
    In: 'Joyi',
    Type: 'Turi',
    Required: 'Majburiy',
    yes: 'ha',
    no: "yo'q",
    'Only routes for API tokens': "Faqat API tokenlar uchun yo'llar",
    'Download the description (JSON)': 'Tavsifni yuklab olish (JSON)',
    'Details of {route}': '{route} tafsilotlari',
    Token: 'Token',
  },
  ru: {
    'Getting started with the API': 'Начало работы с API',
    'Create a token above and give it only the permissions the program needs. Copy the value: it is shown once.':
      'Создайте токен выше и дайте ему только те права, которые нужны программе. Скопируйте значение: оно показывается один раз.',
    'Send the token in the {header} header of every request:': 'Передавайте токен в заголовке {header} каждого запроса:',
    'Lists come in pages: send {next} of an answer as {cursor} to read the next page, and {limit} for the page size.':
      'Списки отдаются страницами: чтобы прочитать следующую, передайте {next} из ответа как {cursor}, а размер страницы — в {limit}.',
    'A token only reads. In the reference below, routes marked "Token" accept it, and each route names the permission it needs.':
      'Токен только читает. В справочнике ниже маршруты с отметкой «Токен» принимают его, и у каждого маршрута указано нужное право.',
    'Every error answer is JSON with {code} and {message}; give {requestId} when you ask for help.':
      'Каждый ответ с ошибкой — JSON с полями {code} и {message}; при обращении в поддержку назовите {requestId}.',
    'Common errors': 'Частые ошибки',
    Status: 'Статус',
    Code: 'Код',
    Meaning: 'Значение',
    'The token is unknown, revoked or expired.': 'Токен неизвестен, отозван или истёк.',
    'Tokens cannot call this route: they only read, never change.':
      'Этот маршрут недоступен токенам: они только читают и ничего не меняют.',
    'The token was not given the permission this route needs.': 'У токена нет права, нужного для этого маршрута.',
    'A value is wrong; field names it.': 'Неверное значение; какое именно — указано в field.',
    'More than 300 requests in a minute; wait the seconds in Retry-After.':
      'Больше 300 запросов в минуту; подождите столько секунд, сколько указано в Retry-After.',
    'one of {values}': 'одно из: {values}',
    'array of {type}': 'массив {type}',
    'Needs the permission {permission}': 'Нужно право {permission}',
    'Any signed-in user': 'Любой вошедший пользователь',
    'No sign-in': 'Без входа',
    'Only the agent on a computer': 'Только агент на компьютере',
    'the whole organization': 'вся организация',
    'a fresh verification': 'повторное подтверждение',
    'also needs': 'также нужно:',
    'An API token may call it': 'Доступно API-токену',
    'Not for API tokens': 'Не для API-токенов',
    Parameters: 'Параметры',
    'Request fields (JSON)': 'Поля запроса (JSON)',
    Answers: 'Ответы',
    In: 'Где',
    Type: 'Тип',
    Required: 'Обязательно',
    yes: 'да',
    no: 'нет',
    'Only routes for API tokens': 'Только маршруты для API-токенов',
    'Download the description (JSON)': 'Скачать описание (JSON)',
    'Details of {route}': 'Подробности {route}',
    Token: 'Токен',
  },
};

export default part;
