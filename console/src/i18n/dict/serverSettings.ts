import type { Part } from '../types';

/** Server-wide settings, the support contact and the announcement (map 18.1, D-268). */
const part: Part = {
  uz: {
    'Help': 'Yordam',
    'Help: {name}': 'Yordam: {name}',
    'Help and support': "Yordam va qo'llab-quvvatlash",
    'Server settings': 'Server sozlamalari',
    'Settings for the whole service. Changes take effect within a few seconds, without a restart.':
      "Butun xizmat uchun sozlamalar. O'zgarishlar bir necha soniyada, qayta ishga tushirmasdan kuchga kiradi.",
    'Loading the server settings': 'Server sozlamalari yuklanmoqda',
    'Support name': "Qo'llab-quvvatlash nomi",
    'Phone': 'Telefon',
    'Web or Telegram link': 'Veb yoki Telegram havolasi',
    'Announcement': "E'lon",
    'Shown until': "Ko'rsatish muddati",
    'Language of new organizations': 'Yangi tashkilotlar tili',
    'Settings': 'Sozlamalar',
    'The link must start with https://.': 'Havola https:// bilan boshlanishi kerak.',
    'The end of the announcement must be in the future.': "E'lon tugash vaqti kelajakda bo'lishi kerak.",
    'Settings saved.': 'Sozlamalar saqlandi.',
    'Someone changed the settings meanwhile. Load them again to see the new values.':
      "Shu orada kimdir sozlamalarni o'zgartirdi. Yangi qiymatlarni ko'rish uchun ularni qayta yuklang.",
    'Check this field: {field}.': 'Ushbu maydonni tekshiring: {field}.',
    'Support contact': "Qo'llab-quvvatlash aloqasi",
    'Shown on the sign-in page and on every user’s profile page. Leave a field empty to hide it.':
      "Kirish sahifasida va har bir foydalanuvchining profil sahifasida ko'rsatiladi. Yashirish uchun maydonni bo'sh qoldiring.",
    'For example: ClassGuard help desk': "Masalan: ClassGuard yordam xizmati",
    'A banner for every signed-in user of every organization. Unlike maintenance mode it blocks nothing. Leave the text empty to remove it.':
      "Barcha tashkilotlarning tizimga kirgan har bir foydalanuvchisi uchun banner. Texnik xizmat rejimidan farqli o'laroq, u hech narsani to'smaydi. Olib tashlash uchun matnni bo'sh qoldiring.",
    'This announcement has ended and is no longer shown.': "Bu e'lon muddati tugagan va endi ko'rsatilmaydi.",
    'Information': "Ma'lumot",
    'Without an end it stays until you remove it.': "Tugash vaqtisiz u siz olib tashlaguningizcha qoladi.",
    'The language of e-mails, reports and CSV files of an organization created from now on. Its Owner can change it later.':
      "Bundan keyin yaratiladigan tashkilotning elektron xatlari, hisobotlari va CSV fayllari tili. Uning egasi keyinroq o'zgartirishi mumkin.",
    'Language': 'Til',
    'Last changed {time} by {name}.': "Oxirgi o'zgarish: {time}, {name}.",
    'Not changed yet.': "Hali o'zgartirilmagan.",
    'Startup settings': 'Ishga tushirish sozlamalari',
    'Read from this server’s settings file at its start. They change only in that file and take effect at the next start. Secret files are only shown as set or not set.':
      "Server ishga tushganda uning sozlamalar faylidan o'qiladi. Ular faqat shu faylda o'zgaradi va keyingi ishga tushishda kuchga kiradi. Maxfiy fayllar faqat berilgan yoki berilmagan deb ko'rsatiladi.",
    'Setting': 'Sozlama',
    'Value': 'Qiymat',
    'Secret file set': 'Maxfiy fayl berilgan',
    'Not set': 'Berilmagan',
  },
  ru: {
    'Help': 'Помощь',
    'Help: {name}': 'Помощь: {name}',
    'Help and support': 'Помощь и поддержка',
    'Server settings': 'Настройки сервера',
    'Settings for the whole service. Changes take effect within a few seconds, without a restart.':
      'Настройки для всего сервиса. Изменения вступают в силу через несколько секунд, без перезапуска.',
    'Loading the server settings': 'Загрузка настроек сервера',
    'Support name': 'Название поддержки',
    'Phone': 'Телефон',
    'Web or Telegram link': 'Ссылка на сайт или Telegram',
    'Announcement': 'Объявление',
    'Shown until': 'Показывать до',
    'Language of new organizations': 'Язык новых организаций',
    'Settings': 'Настройки',
    'The link must start with https://.': 'Ссылка должна начинаться с https://.',
    'The end of the announcement must be in the future.': 'Окончание объявления должно быть в будущем.',
    'Settings saved.': 'Настройки сохранены.',
    'Someone changed the settings meanwhile. Load them again to see the new values.':
      'Тем временем кто-то изменил настройки. Загрузите их снова, чтобы увидеть новые значения.',
    'Check this field: {field}.': 'Проверьте поле: {field}.',
    'Support contact': 'Контакт поддержки',
    'Shown on the sign-in page and on every user’s profile page. Leave a field empty to hide it.':
      'Показывается на странице входа и в профиле каждого пользователя. Оставьте поле пустым, чтобы скрыть его.',
    'For example: ClassGuard help desk': 'Например: служба поддержки ClassGuard',
    'A banner for every signed-in user of every organization. Unlike maintenance mode it blocks nothing. Leave the text empty to remove it.':
      'Баннер для каждого вошедшего пользователя всех организаций. В отличие от режима обслуживания ничего не блокирует. Оставьте текст пустым, чтобы убрать его.',
    'This announcement has ended and is no longer shown.': 'Срок этого объявления истёк, оно больше не показывается.',
    'Information': 'Информация',
    'Without an end it stays until you remove it.': 'Без даты окончания оно остаётся, пока вы его не уберёте.',
    'The language of e-mails, reports and CSV files of an organization created from now on. Its Owner can change it later.':
      'Язык писем, отчётов и CSV-файлов организаций, создаваемых с этого момента. Владелец может изменить его позже.',
    'Language': 'Язык',
    'Last changed {time} by {name}.': 'Последнее изменение: {time}, {name}.',
    'Not changed yet.': 'Ещё не изменялись.',
    'Startup settings': 'Параметры запуска',
    'Read from this server’s settings file at its start. They change only in that file and take effect at the next start. Secret files are only shown as set or not set.':
      'Читаются из файла настроек сервера при запуске. Меняются только в этом файле и вступают в силу при следующем запуске. Секретные файлы показываются только как заданные или не заданные.',
    'Setting': 'Параметр',
    'Value': 'Значение',
    'Secret file set': 'Секретный файл задан',
    'Not set': 'Не задано',
  },
};

export default part;
