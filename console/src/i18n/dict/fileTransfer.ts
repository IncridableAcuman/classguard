import type { Part } from '../types';

/** Files to computers (map section 11, item 8, D-269). */
const part: Part = {
  uz: {
    'Files': 'Fayllar',
    'Send files such as lesson materials to computers, rooms or branches. They are saved in the ClassGuard folder; the agent checks the signed checksum and never runs a file.':
      "Dars materiallari kabi fayllarni kompyuterlar, xonalar yoki filiallarga yuboring. Ular ClassGuard papkasiga saqlanadi; agent imzolangan nazorat yig'indisini tekshiradi va faylni hech qachon ishga tushirmaydi.",
    'Upload file': 'Fayl yuklash',
    'Loading files': 'Fayllar yuklanmoqda',
    'Uploaded files': 'Yuklangan fayllar',
    'No files': "Fayllar yo'q",
    'Upload a file to send it to computers.': 'Kompyuterlarga yuborish uchun fayl yuklang.',
    'Send': 'Yuborish',
    'Send {name}': '{name} ni yuborish',
    'Archive file': 'Faylni arxivlash',
    '{name} can no longer be sent after this. Files already on computers stay there.':
      "Bundan keyin {name} yuborilmaydi. Kompyuterlardagi fayllar o'z joyida qoladi.",
    'File {name} archived.': '{name} fayli arxivlandi.',
    'File {name} is ready to send.': '{name} fayli yuborishga tayyor.',
    'Choose a file.': 'Faylni tanlang.',
    'File': 'Fayl',
    'A file with this name exists already. Archive it first.': 'Bu nomli fayl allaqachon bor. Avval uni arxivlang.',
    'The file name may not contain a folder or the characters \\ / : * ? " < > |, and may not start or end with a dot.':
      "Fayl nomida papka yoki \\ / : * ? \" < > | belgilari bo'lmasligi, nuqta bilan boshlanmasligi va tugamasligi kerak.",
    'The file is saved in the ClassGuard folder (Public Documents on Windows, /srv/classguard/files on Linux) and replaces a file of the same name. Computers that are off get it within 7 days.':
      "Fayl ClassGuard papkasiga saqlanadi (Windows'da Umumiy hujjatlar, Linux'da /srv/classguard/files) va shu nomdagi faylni almashtiradi. O'chiq kompyuterlar uni 7 kun ichida oladi.",
  },
  ru: {
    'Files': 'Файлы',
    'Send files such as lesson materials to computers, rooms or branches. They are saved in the ClassGuard folder; the agent checks the signed checksum and never runs a file.':
      'Отправляйте файлы, например материалы урока, на компьютеры, в кабинеты или филиалы. Они сохраняются в папку ClassGuard; агент проверяет подписанную контрольную сумму и никогда не запускает файл.',
    'Upload file': 'Загрузить файл',
    'Loading files': 'Загрузка файлов',
    'Uploaded files': 'Загруженные файлы',
    'No files': 'Файлов нет',
    'Upload a file to send it to computers.': 'Загрузите файл, чтобы отправить его на компьютеры.',
    'Send': 'Отправить',
    'Send {name}': 'Отправить {name}',
    'Archive file': 'Архивировать файл',
    '{name} can no longer be sent after this. Files already on computers stay there.':
      'После этого {name} нельзя будет отправить. Файлы на компьютерах останутся.',
    'File {name} archived.': 'Файл {name} архивирован.',
    'File {name} is ready to send.': 'Файл {name} готов к отправке.',
    'Choose a file.': 'Выберите файл.',
    'File': 'Файл',
    'A file with this name exists already. Archive it first.': 'Файл с таким именем уже есть. Сначала архивируйте его.',
    'The file name may not contain a folder or the characters \\ / : * ? " < > |, and may not start or end with a dot.':
      'Имя файла не может содержать папку или символы \\ / : * ? " < > |, начинаться или заканчиваться точкой.',
    'The file is saved in the ClassGuard folder (Public Documents on Windows, /srv/classguard/files on Linux) and replaces a file of the same name. Computers that are off get it within 7 days.':
      'Файл сохраняется в папку ClassGuard («Общие документы» в Windows, /srv/classguard/files в Linux) и заменяет файл с тем же именем. Выключенные компьютеры получат его в течение 7 дней.',
  },
};

export default part;
