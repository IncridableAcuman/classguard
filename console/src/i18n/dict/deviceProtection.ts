import type { Part } from '../types';

/** Protection state and inventory on request on the device page (FR-INV-001, FR-INV-002, FR-INV-004, D-239). */
const part: Part = {
  uz: {
    'Inventory requested. The computer reports within a few minutes while it is online.':
      "Inventarizatsiya so'raldi. Kompyuter onlayn bo'lsa, bir necha daqiqada xabar beradi.",
    'Requesting…': "So'ralmoqda…",
    'Collect inventory now': "Inventarizatsiyani hozir o'tkazish",
    'Not reported yet. Agents of this version report it with the inventory.':
      "Hali xabar qilinmagan. Ushbu versiyadagi agentlar uni inventarizatsiya bilan birga yuboradi.",
    'Missing system updates': "O'rnatilmagan tizim yangilanishlari",
    'checked {time}': 'tekshirilgan: {time}',
    'Reported {time}': 'Xabar qilingan: {time}',
    'Policy results are not collected yet.': "Siyosat natijalari hali yig'ilmaydi.",
  },
  ru: {
    'Inventory requested. The computer reports within a few minutes while it is online.':
      'Инвентаризация запрошена. Если компьютер в сети, он сообщит данные в течение нескольких минут.',
    'Requesting…': 'Запрос…',
    'Collect inventory now': 'Провести инвентаризацию сейчас',
    'Not reported yet. Agents of this version report it with the inventory.':
      'Пока не передано. Агенты этой версии передают эти данные вместе с инвентаризацией.',
    'Missing system updates': 'Неустановленные обновления системы',
    'checked {time}': 'проверено {time}',
    'Reported {time}': 'Передано {time}',
    'Policy results are not collected yet.': 'Результаты политик пока не собираются.',
  },
};

export default part;
