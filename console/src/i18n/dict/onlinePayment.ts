import type { Part } from '../types';

/** Online payment of invoices with Payme or Click (map 17.7, D-245). */
const part: Part = {
  uz: {
    'Pay with {provider}': "{provider} orqali to'lash",
    'Pay invoice {number} with {provider}': "{number} hisobini {provider} orqali to'lash",
    'Opening…': 'Ochilmoqda…',
    'This invoice is already paid or cancelled. Reload the page.':
      "Bu hisob allaqachon to'langan yoki bekor qilingan. Sahifani yangilang.",
    'Pay an open invoice online: the plan applies as soon as the payment is confirmed. Card details are entered on the payment service, never in ClassGuard.':
      "Ochiq hisobni onlayn to'lang: to'lov tasdiqlanishi bilan tarif qo'llanadi. Karta ma'lumotlari ClassGuard'da emas, to'lov xizmatida kiritiladi.",
  },
  ru: {
    'Pay with {provider}': 'Оплатить через {provider}',
    'Pay invoice {number} with {provider}': 'Оплатить счёт {number} через {provider}',
    'Opening…': 'Открывается…',
    'This invoice is already paid or cancelled. Reload the page.': 'Этот счёт уже оплачен или отменён. Обновите страницу.',
    'Pay an open invoice online: the plan applies as soon as the payment is confirmed. Card details are entered on the payment service, never in ClassGuard.':
      'Оплатите открытый счёт онлайн: тариф применяется сразу после подтверждения оплаты. Данные карты вводятся в платёжном сервисе, а не в ClassGuard.',
  },
};

export default part;
