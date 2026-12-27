import type { Part } from '../types';

/** Program rules of a rule set (map 9.2 to 9.4, D-257). */
const part: Part = {
  uz: {
    'No program rules': "Dastur qoidalari yo'q",
    'Block the listed programs': "Ro'yxatdagi dasturlarni bloklash",
    'Allow only the listed programs': "Faqat ro'yxatdagi dasturlarga ruxsat berish",
    'Programs': 'Dasturlar',
    'Line {line} of programs is not a program name or folder: “{value}”. Write it like steam.exe or C:\\Games\\.':
      "Dasturlarning {line}-qatori dastur nomi yoki papka emas: “{value}”. steam.exe yoki C:\\Games\\ kabi yozing.",
    'List at least one program, and at most 200, for this program rule.':
      "Bu dastur qoidasi uchun kamida bitta va ko'pi bilan 200 ta dastur yozing.",
    'Programs are not controlled by this rule set.': "Bu qoidalar to'plami dasturlarni nazorat qilmaydi.",
    'The listed programs are closed at once when they start on a computer that follows this rule set.':
      "Ro'yxatdagi dasturlar shu qoidalar to'plamiga bo'ysunadigan kompyuterda ishga tushishi bilan darhol yopiladi.",
    'Only the listed programs and Windows itself can run in the student’s session; every other program is closed. Linux computers support only blocking.':
      "O'quvchi seansida faqat ro'yxatdagi dasturlar va Windowsning o'zi ishlaydi; boshqa har qanday dastur yopiladi. Linux kompyuterlarida faqat bloklash ishlaydi.",
    'Programs, one per line: a file name (steam.exe) or a folder (C:\\Games\\)':
      'Dasturlar, har qatorda bittadan: fayl nomi (steam.exe) yoki papka (C:\\Games\\)',
    '{mode}: {count} program(s)': '{mode}: {count} ta dastur',
  },
  ru: {
    'No program rules': 'Без правил для программ',
    'Block the listed programs': 'Блокировать программы из списка',
    'Allow only the listed programs': 'Разрешить только программы из списка',
    'Programs': 'Программы',
    'Line {line} of programs is not a program name or folder: “{value}”. Write it like steam.exe or C:\\Games\\.':
      'Строка {line} программ — не имя программы и не папка: «{value}». Пишите как steam.exe или C:\\Games\\.',
    'List at least one program, and at most 200, for this program rule.':
      'Для этого правила укажите хотя бы одну программу, но не больше 200.',
    'Programs are not controlled by this rule set.': 'Этот набор правил не управляет программами.',
    'The listed programs are closed at once when they start on a computer that follows this rule set.':
      'Программы из списка сразу закрываются при запуске на компьютере с этим набором правил.',
    'Only the listed programs and Windows itself can run in the student’s session; every other program is closed. Linux computers support only blocking.':
      'В сеансе ученика работают только программы из списка и сама Windows; любая другая программа закрывается. На компьютерах с Linux доступна только блокировка.',
    'Programs, one per line: a file name (steam.exe) or a folder (C:\\Games\\)':
      'Программы, по одной в строке: имя файла (steam.exe) или папка (C:\\Games\\)',
    '{mode}: {count} program(s)': '{mode}: программ — {count}',
  },
};

export default part;
