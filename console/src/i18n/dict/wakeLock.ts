import type { Part } from '../types';

/** Wake-on-LAN and the screen lock (map 11.12, 11.13; D-280). */
const part: Part = {
  uz: {
    'Turn on': 'Yoqish',
    'Lock the screen': 'Ekranni qulflash',
    'Unlock the screen': 'Ekran qulfini ochish',
    'A computer that is on in the same network or room sends the Wake-on-LAN signal. The computer turns on only if Wake-on-LAN is switched on in its settings and it is connected by cable.':
      "Shu tarmoq yoki xonadagi yoqilgan kompyuter Wake-on-LAN signalini yuboradi. Kompyuter faqat sozlamalarida Wake-on-LAN yoqilgan va kabel orqali ulangan bo'lsa yonadi.",
    'A full-screen notice covers the screen and the keyboard is blocked until you unlock it or the time is over. Programs keep running; nothing is lost.':
      "Ekranni to'liq ekranli xabar yopadi va qulfni ochmaguningizcha yoki vaqt tugamaguncha klaviatura ishlamaydi. Dasturlar ishlashda davom etadi, hech narsa yo'qolmaydi.",
    'The screen lock notice is removed and the computer can be used again.':
      "Ekran qulfi xabari olib tashlanadi va kompyuterdan yana foydalanish mumkin bo'ladi.",
    'The computer is already on.': 'Kompyuter allaqachon yoqilgan.',
    'The computer has not reported its network card yet, so it cannot be turned on remotely. It needs a recent agent and one connection.':
      "Kompyuter hali tarmoq kartasi haqida xabar bermagan, shuning uchun uni masofadan yoqib bo'lmaydi. Unga yangi agent va bir marta ulanish kerak.",
    'No computer is on in the same network or room to send the signal. Turn on one computer there first.':
      "Signal yuborish uchun shu tarmoq yoki xonada yoqilgan kompyuter yo'q. Avval u yerdagi bitta kompyuterni yoqing.",
    'Every computer of the room is already on.': 'Xonadagi barcha kompyuterlar allaqachon yoqilgan.',
    'Turn on all computers…': 'Barcha kompyuterlarni yoqish…',
    'Lock all screens…': 'Barcha ekranlarni qulflash…',
    'Unlock all screens…': 'Barcha ekranlar qulfini ochish…',
    'Turn on (signal sent by another computer)': 'Yoqish (signalni boshqa kompyuter yubordi)',
    'Turn on another computer': 'Boshqa kompyuterni yoqish',
    'Lock the screen for {count} minutes': 'Ekranni {count} daqiqaga qulflash',
    'Choose 1 to 240 minutes.': '1 dan 240 gacha daqiqa tanlang.',
    'For how many minutes (1 to 240)': 'Necha daqiqaga (1 dan 240 gacha)',
    'Notice on the screen (optional)': 'Ekrandagi xabar (ixtiyoriy)',
    'Without a notice the standard one is shown: "The computer was locked by the teacher. Please look at the teacher."':
      "Xabar yozilmasa, odatiy xabar ko'rsatiladi: \"Kompyuter o'qituvchi tomonidan qulflandi. Iltimos, o'qituvchiga qarang.\"",
  },
  ru: {
    'Turn on': 'Включить',
    'Lock the screen': 'Заблокировать экран',
    'Unlock the screen': 'Разблокировать экран',
    'A computer that is on in the same network or room sends the Wake-on-LAN signal. The computer turns on only if Wake-on-LAN is switched on in its settings and it is connected by cable.':
      'Включённый компьютер той же сети или кабинета отправляет сигнал Wake-on-LAN. Компьютер включится, только если в его настройках включён Wake-on-LAN и он подключён кабелем.',
    'A full-screen notice covers the screen and the keyboard is blocked until you unlock it or the time is over. Programs keep running; nothing is lost.':
      'Экран закрывает полноэкранное сообщение, клавиатура заблокирована, пока вы не снимете блокировку или не истечёт время. Программы продолжают работать, ничего не теряется.',
    'The screen lock notice is removed and the computer can be used again.':
      'Сообщение блокировки убирается, и компьютером снова можно пользоваться.',
    'The computer is already on.': 'Компьютер уже включён.',
    'The computer has not reported its network card yet, so it cannot be turned on remotely. It needs a recent agent and one connection.':
      'Компьютер ещё не сообщил о своей сетевой карте, поэтому его нельзя включить удалённо. Нужен новый агент и одно подключение.',
    'No computer is on in the same network or room to send the signal. Turn on one computer there first.':
      'В той же сети или кабинете нет включённого компьютера, чтобы отправить сигнал. Сначала включите там один компьютер.',
    'Every computer of the room is already on.': 'Все компьютеры кабинета уже включены.',
    'Turn on all computers…': 'Включить все компьютеры…',
    'Lock all screens…': 'Заблокировать все экраны…',
    'Unlock all screens…': 'Разблокировать все экраны…',
    'Turn on (signal sent by another computer)': 'Включение (сигнал отправил другой компьютер)',
    'Turn on another computer': 'Включение другого компьютера',
    'Lock the screen for {count} minutes': [
      'Заблокировать экран на {count} минуту',
      'Заблокировать экран на {count} минуты',
      'Заблокировать экран на {count} минут',
    ],
    'Choose 1 to 240 minutes.': 'Укажите от 1 до 240 минут.',
    'For how many minutes (1 to 240)': 'На сколько минут (от 1 до 240)',
    'Notice on the screen (optional)': 'Сообщение на экране (необязательно)',
    'Without a notice the standard one is shown: "The computer was locked by the teacher. Please look at the teacher."':
      'Без сообщения показывается стандартное: «Компьютер заблокирован преподавателем. Пожалуйста, посмотрите на преподавателя».',
  },
};

export default part;
