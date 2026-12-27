import type { Part } from '../types';

/** Device tags on the Devices page and the device page (map 5.16, D-248). */
const part: Part = {
  uz: {
    Tag: 'Teg',
    Tags: 'Teglar',
    'Any tag': 'Istalgan teg',
    'Show devices with this tag': "Shu tegli qurilmalarni ko'rsatish",
    'Edit tags…': "Teglarni o'zgartirish…",
    'No tags.': "Teglar yo'q.",
    'Tags of {name}': '{name} teglari',
    'Tags help find computers; they give no access and no rules.':
      "Teglar kompyuterlarni topishga yordam beradi; ular ruxsat ham, qoida ham bermaydi.",
    'Tags help you find computers, for example "Projector" or "Teacher". They give no access and no rules.':
      "Teglar kompyuterlarni topishga yordam beradi, masalan, \"Proyektor\" yoki \"O'qituvchi\". Ular ruxsat ham, qoida ham bermaydi.",
    'Remove tag {tag}': '{tag} tegini olib tashlash',
    'New tag': 'Yangi teg',
    'Add tag': "Teg qo'shish",
    'Save tags': 'Teglarni saqlash',
    'Tags of {name} saved.': '{name} teglari saqlandi.',
    '{count} of 10 tags': '10 tadan {count} ta teg',
    'Type a tag first.': 'Avval tegni yozing.',
    'A tag has 1 to 30 letters, digits, spaces, "-", "_" or ".", and starts with a letter or digit.':
      'Teg 1 dan 30 gacha harf, raqam, bo\'sh joy, "-", "_" yoki "." belgisidan iborat bo\'ladi va harf yoki raqam bilan boshlanadi.',
    'This computer already has this tag.': 'Bu kompyuterda shu teg allaqachon bor.',
    'A computer has at most 10 tags.': "Kompyuterda ko'pi bilan 10 ta teg bo'ladi.",
  },
  ru: {
    Tag: 'Тег',
    Tags: 'Теги',
    'Any tag': 'Любой тег',
    'Show devices with this tag': 'Показать устройства с этим тегом',
    'Edit tags…': 'Изменить теги…',
    'No tags.': 'Тегов нет.',
    'Tags of {name}': 'Теги {name}',
    'Tags help find computers; they give no access and no rules.':
      'Теги помогают находить компьютеры; они не дают ни доступа, ни правил.',
    'Tags help you find computers, for example "Projector" or "Teacher". They give no access and no rules.':
      'Теги помогают находить компьютеры, например «Проектор» или «Учитель». Они не дают ни доступа, ни правил.',
    'Remove tag {tag}': 'Удалить тег {tag}',
    'New tag': 'Новый тег',
    'Add tag': 'Добавить тег',
    'Save tags': 'Сохранить теги',
    'Tags of {name} saved.': 'Теги {name} сохранены.',
    '{count} of 10 tags': '{count} из 10 тегов',
    'Type a tag first.': 'Сначала введите тег.',
    'A tag has 1 to 30 letters, digits, spaces, "-", "_" or ".", and starts with a letter or digit.':
      'Тег содержит от 1 до 30 букв, цифр, пробелов, «-», «_» или «.» и начинается с буквы или цифры.',
    'This computer already has this tag.': 'У этого компьютера уже есть такой тег.',
    'A computer has at most 10 tags.': 'У компьютера может быть не больше 10 тегов.',
  },
};

export default part;
