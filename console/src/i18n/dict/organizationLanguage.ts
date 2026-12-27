import type { Part } from '../types';

/** D-236: the organization's language for the texts the server writes (organization settings page). */
const part: Part = {
  uz: {
    'Language of e-mails and reports': 'Xatlar va hisobotlar tili',
    'E-mails and reports will be written in {language}.': 'Xatlar va hisobotlar endi shu tilda yoziladi: {language}.',
    'Someone else changed the organization in the meantime. The page shows the new settings.':
      "Shu vaqt ichida tashkilotni boshqa kishi o'zgartirdi. Sahifada yangi sozlamalar ko'rsatilgan.",
    'Alert and report e-mails, report titles and columns and CSV files use this language. Everyone still chooses the language of their own console.':
      "Ogohlantirish va hisobot xatlari, hisobot sarlavhalari va ustunlari hamda CSV fayllar shu tilda bo'ladi. Konsol tilini har kim o'zi tanlaydi.",
    'Save language': 'Tilni saqlash',
  },
  ru: {
    'Language of e-mails and reports': 'Язык писем и отчётов',
    'E-mails and reports will be written in {language}.': 'Письма и отчёты теперь будут на этом языке: {language}.',
    'Someone else changed the organization in the meantime. The page shows the new settings.':
      'За это время организацию изменил кто-то другой. На странице показаны новые настройки.',
    'Alert and report e-mails, report titles and columns and CSV files use this language. Everyone still chooses the language of their own console.':
      'На этом языке пишутся письма об оповещениях и отчётах, названия и столбцы отчётов и файлы CSV. Язык своей консоли каждый выбирает сам.',
    'Save language': 'Сохранить язык',
  },
};

export default part;
