import type { Part } from '../types';

/** Policy delivery and results on the device, policy and group pages (FR-POL-002 to FR-POL-005, D-240, D-153). */
const part: Part = {
  uz: {
    Applied: "Qo'llandi",
    Failed: 'Xatolik',
    'Not supported': "Qo'llab-quvvatlanmaydi",
    'Device settings from policies': 'Siyosatlardan qurilma sozlamalari',
    'Loading device settings': 'Qurilma sozlamalari yuklanmoqda',
    'No policy manages a setting of this computer.': 'Bu kompyuterning hech bir sozlamasini siyosat boshqarmaydi.',
    Setting: 'Sozlama',
    Value: 'Qiymat',
    'From policies': 'Siyosatlardan',
    'Result on the computer': 'Kompyuterdagi natija',
    'None: the computer puts the original value back': "Yo'q: kompyuter asl qiymatni qaytaradi",
    'For older rules; the current ones are not reported yet.': 'Eski qoidalar uchun; joriylari haqida hali xabar yo\'q.',
    'Results on computers': 'Kompyuterlardagi natijalar',
    'All results': 'Barcha natijalar',
    'Loading results': 'Natijalar yuklanmoqda',
    'No computer with this result': "Bunday natijali kompyuter yo'q",
    'No computer gets this policy yet': 'Bu siyosatni hali hech bir kompyuter olmaydi',
    'Computers of the assigned groups appear here once the policy has a published version with a managed setting.':
      "Siyosatning boshqariladigan sozlamali e'lon qilingan versiyasi bo'lgach, biriktirilgan guruhlar kompyuterlari shu yerda ko'rinadi.",
    Reported: 'Xabar qilingan',
    '(not the current version yet)': '(hali joriy versiya emas)',
    'With the signed rules of each computer': 'Har bir kompyuterning imzolangan qoidalari bilan',
    'Needs a published version and a group': "E'lon qilingan versiya va guruh kerak",
    'See the results on computers below': "Quyida kompyuterlardagi natijalarni ko'ring",
    'No computer gets it yet': 'Hali hech bir kompyuter olmaydi',
    'The current version goes to the computers of the assigned groups with their signed rules; each computer reports per setting whether it applied it (D-240).':
      "Joriy versiya biriktirilgan guruhlar kompyuterlariga imzolangan qoidalar bilan boradi; har bir kompyuter har bir sozlama bo'yicha uni qo'llagani haqida xabar beradi (D-240).",
    'The active computers of this group receive the current version of these policies with their signed rules; the results are on each policy and computer page.':
      "Bu guruhning faol kompyuterlari ushbu siyosatlarning joriy versiyasini imzolangan qoidalar bilan oladi; natijalar har bir siyosat va kompyuter sahifasida.",
  },
  ru: {
    Applied: 'Применено',
    Failed: 'Ошибка',
    'Not supported': 'Не поддерживается',
    'Device settings from policies': 'Настройки устройства из политик',
    'Loading device settings': 'Загрузка настроек устройства',
    'No policy manages a setting of this computer.': 'Ни одна политика не управляет настройками этого компьютера.',
    Setting: 'Настройка',
    Value: 'Значение',
    'From policies': 'Из политик',
    'Result on the computer': 'Результат на компьютере',
    'None: the computer puts the original value back': 'Нет: компьютер вернёт исходное значение',
    'For older rules; the current ones are not reported yet.': 'Для старых правил; о текущих сообщений ещё нет.',
    'Results on computers': 'Результаты на компьютерах',
    'All results': 'Все результаты',
    'Loading results': 'Загрузка результатов',
    'No computer with this result': 'Нет компьютеров с таким результатом',
    'No computer gets this policy yet': 'Эту политику пока не получает ни один компьютер',
    'Computers of the assigned groups appear here once the policy has a published version with a managed setting.':
      'Компьютеры назначенных групп появятся здесь, когда у политики будет опубликованная версия с управляемой настройкой.',
    Reported: 'Сообщено',
    '(not the current version yet)': '(ещё не текущая версия)',
    'With the signed rules of each computer': 'С подписанными правилами каждого компьютера',
    'Needs a published version and a group': 'Нужны опубликованная версия и группа',
    'See the results on computers below': 'Результаты на компьютерах — ниже',
    'No computer gets it yet': 'Пока не получает ни один компьютер',
    'The current version goes to the computers of the assigned groups with their signed rules; each computer reports per setting whether it applied it (D-240).':
      'Текущая версия доставляется компьютерам назначенных групп вместе с подписанными правилами; каждый компьютер сообщает по каждой настройке, применил ли он её (D-240).',
    'The active computers of this group receive the current version of these policies with their signed rules; the results are on each policy and computer page.':
      'Активные компьютеры этой группы получают текущую версию этих политик с подписанными правилами; результаты — на страницах политик и компьютеров.',
  },
};

export default part;
