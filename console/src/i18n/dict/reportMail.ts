import type { Part } from '../types';

/** Scheduled reports by e-mail (map 15.8, D-237). */
const part: Part = {
  uz: {
    'Built automatically and kept here for 90 days. Each run can also be e-mailed as CSV.':
      "Avtomatik tuziladi va bu yerda 90 kun saqlanadi. Har bir natija CSV ko'rinishida elektron pochtaga ham yuborilishi mumkin.",
    "To e-mail reports, set up the organization's e-mail on the Alerts page.":
      "Hisobotlarni elektron pochtaga yuborish uchun Ogohlantirishlar sahifasida tashkilot pochtasini sozlang.",
    "No user may get this report by e-mail: it needs the report's permission and the export permission.":
      "Bu hisobotni pochtada olishga hech kimga ruxsat yo'q: buning uchun hisobot ruxsati va eksport ruxsati kerak.",
    'E-mail each run to': 'Har bir natijani pochtaga yuborish',
    'E-mailed to': 'Pochtaga yuboriladi',
    'No longer allowed to get this report': "Endi bu hisobotni olishga ruxsati yo'q",
    'Change who gets {report} by e-mail': "{report} hisobotini pochtada kim olishini o'zgartirish",
    'Who gets {report} by e-mail': '{report} hisobotini pochtada kim oladi',
    '{report} is no longer e-mailed.': '{report} endi pochtaga yuborilmaydi.',
    'Recipients of {report} saved.': '{report} oluvchilari saqlandi.',
    "The organization's e-mail is not set up or is turned off. Set it up on the Alerts page.":
      "Tashkilot pochtasi sozlanmagan yoki o'chirilgan. Uni Ogohlantirishlar sahifasida sozlang.",
  },
  ru: {
    'Built automatically and kept here for 90 days. Each run can also be e-mailed as CSV.':
      'Формируются автоматически и хранятся здесь 90 дней. Каждый результат можно также отправлять по почте в CSV.',
    "To e-mail reports, set up the organization's e-mail on the Alerts page.":
      'Чтобы отправлять отчёты по почте, настройте почту организации на странице «Оповещения».',
    "No user may get this report by e-mail: it needs the report's permission and the export permission.":
      'Никто не может получать этот отчёт по почте: нужны право на отчёт и право на экспорт.',
    'E-mail each run to': 'Отправлять каждый результат',
    'E-mailed to': 'Отправляется',
    'No longer allowed to get this report': 'Больше не может получать этот отчёт',
    'Change who gets {report} by e-mail': 'Изменить, кто получает «{report}» по почте',
    'Who gets {report} by e-mail': 'Кто получает «{report}» по почте',
    '{report} is no longer e-mailed.': '«{report}» больше не отправляется по почте.',
    'Recipients of {report} saved.': 'Получатели «{report}» сохранены.',
    "The organization's e-mail is not set up or is turned off. Set it up on the Alerts page.":
      'Почта организации не настроена или выключена. Настройте её на странице «Оповещения».',
  },
};

export default part;
