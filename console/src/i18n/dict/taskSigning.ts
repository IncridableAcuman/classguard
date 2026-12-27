import type { Part } from '../types';

/** Signed remote actions (map 11, D-254). */
const part: Part = {
  uz: {
    'Every action is signed by the server (key {key}); the computer runs it only when the signature, the computer and the action match.':
      "Har bir amal server tomonidan imzolanadi ({key} kaliti); kompyuter uni faqat imzo, kompyuter va amal mos kelganda bajaradi.",
    'This server has no signing key: computers refuse remote actions until the server administrator sets the rules signing key.':
      "Bu serverda imzolash kaliti yo'q: server administratori qoidalarni imzolash kalitini o'rnatmaguncha kompyuterlar masofaviy amallarni rad etadi.",
  },
  ru: {
    'Every action is signed by the server (key {key}); the computer runs it only when the signature, the computer and the action match.':
      'Каждое действие подписывается сервером (ключ {key}); компьютер выполняет его, только если совпадают подпись, компьютер и действие.',
    'This server has no signing key: computers refuse remote actions until the server administrator sets the rules signing key.':
      'На этом сервере нет ключа подписи: компьютеры отклоняют удалённые действия, пока администратор сервера не задаст ключ подписи правил.',
  },
};

export default part;
