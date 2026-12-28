import type { Part } from '../types';

/** DNS filter and blocked-site counts on the Website rules page (map 8.13 to 8.15, D-261, D-262). */
const part: Part = {
  uz: {
    'DNS filter': 'DNS filtr',
    'Also block at DNS level': 'DNS darajasida ham bloklash',
    'The computers answer "no such site" for the sites of a "block" rule set, for every program and browser. Pages and "allow only" rule sets stay with the browsers. The computers count blocked sites per rule set and day; which site was blocked is never collected.':
      "Kompyuterlar \"bloklash\" qoidalar to'plamidagi saytlarga har qanday dastur va brauzer uchun \"bunday sayt yo'q\" deb javob beradi. Sahifalar va \"faqat ruxsat berilganlar\" to'plamlari brauzerlar orqali ishlaydi. Kompyuterlar bloklangan saytlarni qoidalar to'plami va kun bo'yicha sanaydi; qaysi sayt bloklangani hech qachon yig'ilmaydi.",
    'Changed {time} by {name}': "{time} da {name} o'zgartirdi",
    'DNS filter turned on. Computers take it with their next rules.': 'DNS filtr yoqildi. Kompyuterlar uni keyingi qoidalar bilan oladi.',
    'DNS filter turned off. Computers give back their own DNS settings.': "DNS filtr o'chirildi. Kompyuterlar o'z DNS sozlamalarini qaytaradi.",
    'Someone else changed the DNS filter. Reload the page.': "DNS filtrni boshqa kimdir o'zgartirdi. Sahifani qayta yuklang.",
    'Only an administrator of the whole organization can change the DNS filter.': "DNS filtrni faqat butun tashkilot administratori o'zgartira oladi.",
    'Blocked sites': 'Bloklangan saytlar',
    'How often the DNS filter blocked a site. Only counts are kept, never the sites.':
      "DNS filtr saytni necha marta bloklagani. Faqat sonlar saqlanadi, saytlarning o'zi hech qachon.",
    'Period': 'Davr',
    'Last {count} days': 'Oxirgi {count} kun',
    'Loading blocked sites': 'Bloklangan saytlar yuklanmoqda',
    'Total blocked': 'Jami bloklangan',
    '{total} blocked on {devices} computers': '{devices} ta kompyuterda {total} marta bloklandi',
    'Turn the DNS filter on to count blocked sites.': 'Bloklangan saytlarni sanash uchun DNS filtrni yoqing.',
    'Blocked per day': "Kunlar bo'yicha bloklangan",
    'By rule set': "Qoidalar to'plami bo'yicha",
    'By room': "Xonalar bo'yicha",
    'No room': "Xonasiz",
    'Blocked in 7 days': '7 kunda bloklangan',
    'Blocked in 30 days': '30 kunda bloklangan',
    'Counted by the DNS filter of the computers; which site was blocked is never collected.':
      "Kompyuterlarning DNS filtri sanagan; qaysi sayt bloklangani hech qachon yig'ilmaydi.",
  },
  ru: {
    'DNS filter': 'DNS-фильтр',
    'Also block at DNS level': 'Блокировать также на уровне DNS',
    'The computers answer "no such site" for the sites of a "block" rule set, for every program and browser. Pages and "allow only" rule sets stay with the browsers. The computers count blocked sites per rule set and day; which site was blocked is never collected.':
      'Компьютеры отвечают «такого сайта нет» на сайты набора правил «блокировать» — для любой программы и браузера. Страницы и наборы «разрешить только» остаются за браузерами. Компьютеры считают блокировки по набору правил и дню; какой сайт был заблокирован, никогда не собирается.',
    'Changed {time} by {name}': 'Изменено {time}, {name}',
    'DNS filter turned on. Computers take it with their next rules.': 'DNS-фильтр включён. Компьютеры получат его со следующими правилами.',
    'DNS filter turned off. Computers give back their own DNS settings.': 'DNS-фильтр выключен. Компьютеры вернут свои настройки DNS.',
    'Someone else changed the DNS filter. Reload the page.': 'DNS-фильтр изменил кто-то другой. Обновите страницу.',
    'Only an administrator of the whole organization can change the DNS filter.': 'DNS-фильтр может изменить только администратор всей организации.',
    'Blocked sites': 'Заблокированные сайты',
    'How often the DNS filter blocked a site. Only counts are kept, never the sites.':
      'Сколько раз DNS-фильтр заблокировал сайт. Хранятся только числа, сами сайты — никогда.',
    'Period': 'Период',
    'Last {count} days': 'Последние {count} дн.',
    'Loading blocked sites': 'Загрузка заблокированных сайтов',
    'Total blocked': 'Всего заблокировано',
    '{total} blocked on {devices} computers': 'Заблокировано {total} раз на {devices} компьютерах',
    'Turn the DNS filter on to count blocked sites.': 'Включите DNS-фильтр, чтобы считать блокировки.',
    'Blocked per day': 'Блокировки по дням',
    'By rule set': 'По наборам правил',
    'By room': 'По кабинетам',
    'No room': 'Без кабинета',
    'Blocked in 7 days': 'Заблокировано за 7 дней',
    'Blocked in 30 days': 'Заблокировано за 30 дней',
    'Counted by the DNS filter of the computers; which site was blocked is never collected.':
      'Считает DNS-фильтр компьютеров; какой сайт был заблокирован, никогда не собирается.',
  },
};

export default part;
