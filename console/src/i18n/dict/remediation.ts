import type { Part } from '../types';

/** Commands that fix things: temporary files and the printing service (map 23.4, D-284). */
const part: Part = {
  uz: {
    'Remove temporary files older than 7 days': "7 kundan eski vaqtinchalik fayllarni o'chirish",
    'Restart the printing service': 'Chop etish xizmatini qayta ishga tushirish',
  },
  ru: {
    'Remove temporary files older than 7 days': 'Удалить временные файлы старше 7 дней',
    'Restart the printing service': 'Перезапустить службу печати',
  },
};

export default part;
