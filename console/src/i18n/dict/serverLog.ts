import type { Part } from '../types';

/** The server log page of the Platform Operator (map 18.9, D-266). */
const part: Part = {
  uz: {
    'Server log': 'Server jurnali',
    'The newest lines this server wrote to its log, newest first, with the same fields as the log on the host.':
      "Ushbu server o'z jurnaliga yozgan eng yangi qatorlar, eng yangisi birinchi, hostdagi jurnal bilan bir xil maydonlar bilan.",
    'Follow': 'Kuzatish',
    'Stop following': "Kuzatishni to'xtatish",
    'Download': 'Yuklab olish',
    'Loading the server log': 'Server jurnali yuklanmoqda',
    '{kept} of at most {capacity} lines kept since {since}. Older lines and lines from before the last start are only in the log on the host.':
      "{since} dan beri ko'pi bilan {capacity} tadan {kept} ta qator saqlangan. Eskiroq qatorlar va oxirgi ishga tushishdan oldingilari faqat hostdagi jurnalda.",
    'No line matches the filter.': 'Filtrga mos qator yo\u2018q.',
    'Log lines': 'Jurnal qatorlari',
    'Older lines': 'Eskiroq qatorlar',
    'Show only this request': "Faqat shu so'rovni ko'rsatish",
    'Error details': 'Xato tafsilotlari',
    'Whole line': "To'liq qator",
    'Every level': 'Barcha darajalar',
    'Errors only': 'Faqat xatolar',
    'Warnings and errors': 'Ogohlantirishlar va xatolar',
    'Information and higher': "Ma'lumot va undan yuqori",
    'Debug and higher': 'Debug va undan yuqori',
    'A request number has letters, digits and dashes, like the number shown with an error message.':
      "So'rov raqami harflar, raqamlar va chiziqchalardan iborat, xato xabari bilan ko'rsatiladigan raqam kabi.",
    'The text may have at most 200 characters.': "Matn ko'pi bilan 200 belgidan iborat bo'lishi mumkin.",
    'Filter log lines': 'Jurnal qatorlarini filtrlash',
    'Level': 'Daraja',
    'Text': 'Matn',
    'In the message or source': 'Xabar yoki manbada',
    'Request number': "So'rov raqami",
  },
  ru: {
    'Server log': 'Журнал сервера',
    'The newest lines this server wrote to its log, newest first, with the same fields as the log on the host.':
      'Последние строки, которые этот сервер записал в журнал, сначала новые, с теми же полями, что и журнал на хосте.',
    'Follow': 'Следить',
    'Stop following': 'Перестать следить',
    'Download': 'Скачать',
    'Loading the server log': 'Загрузка журнала сервера',
    '{kept} of at most {capacity} lines kept since {since}. Older lines and lines from before the last start are only in the log on the host.':
      'Сохранено строк: {kept} из не более {capacity}, начиная с {since}. Более старые строки и строки до последнего запуска есть только в журнале на хосте.',
    'No line matches the filter.': 'Нет строк, подходящих под фильтр.',
    'Log lines': 'Строки журнала',
    'Older lines': 'Более старые строки',
    'Show only this request': 'Показать только этот запрос',
    'Error details': 'Подробности ошибки',
    'Whole line': 'Строка целиком',
    'Every level': 'Все уровни',
    'Errors only': 'Только ошибки',
    'Warnings and errors': 'Предупреждения и ошибки',
    'Information and higher': 'Информация и выше',
    'Debug and higher': 'Отладка и выше',
    'A request number has letters, digits and dashes, like the number shown with an error message.':
      'Номер запроса состоит из букв, цифр и дефисов, как номер, показанный вместе с сообщением об ошибке.',
    'The text may have at most 200 characters.': 'Текст может содержать не более 200 символов.',
    'Filter log lines': 'Фильтр строк журнала',
    'Level': 'Уровень',
    'Text': 'Текст',
    'In the message or source': 'В сообщении или источнике',
    'Request number': 'Номер запроса',
  },
};

export default part;
