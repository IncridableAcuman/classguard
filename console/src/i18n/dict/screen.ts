import type { Part } from '../types';

/** Screen viewing with consent (map 11.7 and 11.8, D-270) and the labels of task kinds made elsewhere. */
const part: Part = {
  uz: {
    'Screen': 'Ekran',
    'Ask to see the screen': "Ekranni ko'rishni so'rash",
    'The person at the computer is asked first and sees a banner with a stop button while you watch. Nothing is recorded.':
      "Avval kompyuterdagi odamdan so'raladi; siz ko'rayotganingizda unda to'xtatish tugmali yozuv turadi. Hech narsa yozib olinmaydi.",
    'A screen session of this computer is already open.': "Bu kompyuterning ekran seansi allaqachon ochiq.",
    'The computer is not active.': 'Kompyuter faol emas.',
    'Ask to see the screen of {device}': "{device} ekranini ko'rishni so'rash",
    'A question with your name appears on the computer. You see the screen only if the person accepts; they can stop it at any time. The request and its answer are written to the audit log.':
      "Kompyuterda ismingiz bilan savol chiqadi. Ekranni faqat odam rozi bo'lsa ko'rasiz; u istalgan vaqtda to'xtatishi mumkin. So'rov va javob audit jurnaliga yoziladi.",
    'Ask': "So'rash",
    'ended by the viewer': "ko'ruvchi tugatdi",
    'stopped by the person at the computer': "kompyuterdagi odam to'xtatdi",
    'refused by the person at the computer': 'kompyuterdagi odam rad etdi',
    'nobody answered': 'hech kim javob bermadi',
    'the viewer left': "ko'ruvchi chiqib ketdi",
    'the 60-minute limit was reached': '60 daqiqalik chegaraga yetildi',
    'the computer stopped sending': "kompyuter yuborishni to'xtatdi",
    'not supported on this computer': "bu kompyuterda qo'llab-quvvatlanmaydi",
    'the question could not be shown': "savolni ko'rsatib bo'lmadi",
    'Waiting for the answer': 'Javob kutilmoqda',
    'Refused': 'Rad etildi',
    'Not started': 'Boshlanmadi',
    'Ended': 'Tugadi',
    'Loading the screen session': 'Ekran seansi yuklanmoqda',
    'Screen of {device}': '{device} ekrani',
    'Back to the computer': 'Kompyuterga qaytish',
    'End session': 'Seansni tugatish',
    'The question is shown on the computer. The picture appears when the person accepts.':
      "Savol kompyuterda ko'rsatildi. Odam rozi bo'lganda tasvir paydo bo'ladi.",
    'Waiting for the first picture…': 'Birinchi tasvir kutilmoqda…',
    'Inventory report': 'Inventarizatsiya hisoboti',
    'Install a program': "Dastur o'rnatish",
    'Send a file': 'Fayl yuborish',
    'Screen viewing': "Ekranni ko'rish",
    'with control ({count} inputs)': 'boshqaruv bilan ({count} ta harakat)',
    'Also control the mouse and keyboard': 'Sichqoncha va klaviaturani ham boshqarish',
    'The question and the banner on the computer say so. Clicks, scrolling, typed text and a few common keys only; no system keys and no windows that need administrator rights.':
      "Kompyuterdagi savol va yozuvda bu aytiladi. Faqat bosish, aylantirish, matn yozish va bir nechta oddiy tugmalar; tizim tugmalari va administrator huquqi kerak bo'lgan oynalar yo'q.",
    'Click the picture to control the computer; while it has focus, your typing goes to the computer. The person at the computer can stop you at any time.':
      "Kompyuterni boshqarish uchun tasvirni bosing; tasvir tanlangan paytda yozganingiz kompyuterga boradi. Kompyuterdagi odam sizni istalgan vaqtda to'xtatishi mumkin.",
    'Screen of {device}, under your control': '{device} ekrani, sizning boshqaruvingizda',
  },
  ru: {
    'Screen': 'Экран',
    'Ask to see the screen': 'Попросить показать экран',
    'The person at the computer is asked first and sees a banner with a stop button while you watch. Nothing is recorded.':
      'Сначала спрашивают человека за компьютером; пока вы смотрите, он видит надпись с кнопкой остановки. Ничего не записывается.',
    'A screen session of this computer is already open.': 'Сеанс экрана этого компьютера уже открыт.',
    'The computer is not active.': 'Компьютер не активен.',
    'Ask to see the screen of {device}': 'Попросить показать экран {device}',
    'A question with your name appears on the computer. You see the screen only if the person accepts; they can stop it at any time. The request and its answer are written to the audit log.':
      'На компьютере появится вопрос с вашим именем. Вы увидите экран, только если человек согласится; он может остановить просмотр в любой момент. Запрос и ответ записываются в журнал аудита.',
    'Ask': 'Попросить',
    'ended by the viewer': 'завершил смотрящий',
    'stopped by the person at the computer': 'остановил человек за компьютером',
    'refused by the person at the computer': 'отказал человек за компьютером',
    'nobody answered': 'никто не ответил',
    'the viewer left': 'смотрящий ушёл',
    'the 60-minute limit was reached': 'достигнут предел 60 минут',
    'the computer stopped sending': 'компьютер перестал отправлять',
    'not supported on this computer': 'не поддерживается на этом компьютере',
    'the question could not be shown': 'вопрос не удалось показать',
    'Waiting for the answer': 'Ожидание ответа',
    'Refused': 'Отказано',
    'Not started': 'Не начат',
    'Ended': 'Завершён',
    'Loading the screen session': 'Загрузка сеанса экрана',
    'Screen of {device}': 'Экран {device}',
    'Back to the computer': 'К компьютеру',
    'End session': 'Завершить сеанс',
    'The question is shown on the computer. The picture appears when the person accepts.':
      'Вопрос показан на компьютере. Изображение появится, когда человек согласится.',
    'Waiting for the first picture…': 'Ожидание первого изображения…',
    'Inventory report': 'Отчёт инвентаризации',
    'Install a program': 'Установить программу',
    'Send a file': 'Отправить файл',
    'Screen viewing': 'Просмотр экрана',
    'with control ({count} inputs)': 'с управлением (действий: {count})',
    'Also control the mouse and keyboard': 'Также управлять мышью и клавиатурой',
    'The question and the banner on the computer say so. Clicks, scrolling, typed text and a few common keys only; no system keys and no windows that need administrator rights.':
      'Об этом сказано в вопросе и в надписи на компьютере. Только щелчки, прокрутка, ввод текста и несколько обычных клавиш; без системных клавиш и без окон, которым нужны права администратора.',
    'Click the picture to control the computer; while it has focus, your typing goes to the computer. The person at the computer can stop you at any time.':
      'Щёлкните по изображению, чтобы управлять компьютером; пока оно в фокусе, ваш ввод идёт на компьютер. Человек за компьютером может остановить вас в любой момент.',
    'Screen of {device}, under your control': 'Экран {device} под вашим управлением',
  },
};

export default part;
