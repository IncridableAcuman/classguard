import type { Part } from '../types';

/** Room alerts and the limits of a healthy room on the Rooms now page (map 22.3, 22.5, D-283). */
const part: Part = {
  uz: {
    'Room alerts': 'Xona ogohlantirishlari',
    'Which alerts': 'Qaysi ogohlantirishlar',
    'Closed in 7 days': '7 kunda yopilganlar',
    'Checked every minute. New alerts are e-mailed to users who turned alert e-mails on (Alerts page) and sent to webhooks that ask for room alerts.':
      "Har daqiqada tekshiriladi. Yangi ogohlantirishlar ogohlantirish xatlarini yoqqan foydalanuvchilarga (Ogohlantirishlar sahifasi) e-mail orqali va xona ogohlantirishlarini so'ragan webhook'larga yuboriladi.",
    'Loading room alerts': 'Xona ogohlantirishlari yuklanmoqda',
    'No open room alert.': "Ochiq xona ogohlantirishi yo'q.",
    'No room alert closed in the last 7 days.': "Oxirgi 7 kunda yopilgan xona ogohlantirishi yo'q.",
    'since {time}': '{time} dan beri',
    'closed {time}': '{time} da yopildi',
    'CO2 warning above (ppm)': 'CO2 ogohlantirish chegarasi (ppm)',
    'CO2 critical above (ppm)': 'CO2 jiddiy chegarasi (ppm)',
    'Lowest temperature (°C)': 'Eng past harorat (°C)',
    'Highest temperature (°C)': 'Eng yuqori harorat (°C)',
    'Lowest humidity (%)': 'Eng past namlik (%)',
    'Highest humidity (%)': 'Eng yuqori namlik (%)',
    'Every limit is a whole number.': "Har bir chegara butun son bo'lishi kerak.",
    'Limits saved. The next check uses them.': 'Chegaralar saqlandi. Keyingi tekshiruv ulardan foydalanadi.',
    'Someone else changed the limits. Reload the page.': "Chegaralarni boshqa kimdir o'zgartirdi. Sahifani qayta yuklang.",
    'Only an administrator of the whole organization can change the limits.':
      "Chegaralarni faqat butun tashkilot administratori o'zgartira oladi.",
    'A limit is out of range, or a highest value is not above its lowest one.':
      "Chegaralardan biri ruxsat etilgan oraliqdan tashqarida yoki eng yuqori qiymat eng pastidan katta emas.",
    'Limits of a healthy room': "Sog'lom xona chegaralari",
    'The recommended values are in use.': 'Tavsiya etilgan qiymatlar ishlatilmoqda.',
    'Save limits': 'Chegaralarni saqlash',
    'Room alert opened': 'Xona ogohlantirishi ochildi',
    'Room alert closed': 'Xona ogohlantirishi yopildi',
  },
  ru: {
    'Room alerts': 'Оповещения кабинетов',
    'Which alerts': 'Какие оповещения',
    'Closed in 7 days': 'Закрытые за 7 дней',
    'Checked every minute. New alerts are e-mailed to users who turned alert e-mails on (Alerts page) and sent to webhooks that ask for room alerts.':
      'Проверяется каждую минуту. Новые оповещения отправляются по e-mail пользователям, включившим письма об оповещениях (страница «Оповещения»), и вебхукам, которые запрашивают оповещения кабинетов.',
    'Loading room alerts': 'Загрузка оповещений кабинетов',
    'No open room alert.': 'Открытых оповещений кабинетов нет.',
    'No room alert closed in the last 7 days.': 'За последние 7 дней оповещения кабинетов не закрывались.',
    'since {time}': 'с {time}',
    'closed {time}': 'закрыто {time}',
    'CO2 warning above (ppm)': 'Предупреждение по CO2 выше (ppm)',
    'CO2 critical above (ppm)': 'Критично по CO2 выше (ppm)',
    'Lowest temperature (°C)': 'Минимальная температура (°C)',
    'Highest temperature (°C)': 'Максимальная температура (°C)',
    'Lowest humidity (%)': 'Минимальная влажность (%)',
    'Highest humidity (%)': 'Максимальная влажность (%)',
    'Every limit is a whole number.': 'Каждый предел — целое число.',
    'Limits saved. The next check uses them.': 'Пределы сохранены. Следующая проверка использует их.',
    'Someone else changed the limits. Reload the page.': 'Пределы изменил кто-то другой. Обновите страницу.',
    'Only an administrator of the whole organization can change the limits.':
      'Пределы может изменить только администратор всей организации.',
    'A limit is out of range, or a highest value is not above its lowest one.':
      'Предел вне допустимого диапазона, или максимальное значение не больше минимального.',
    'Limits of a healthy room': 'Пределы здорового кабинета',
    'The recommended values are in use.': 'Используются рекомендуемые значения.',
    'Save limits': 'Сохранить пределы',
    'Room alert opened': 'Открыто оповещение кабинета',
    'Room alert closed': 'Закрыто оповещение кабинета',
  },
};

export default part;
