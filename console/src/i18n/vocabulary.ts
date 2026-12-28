import type { OrganizationKind } from '../api/types';
import type { Entry } from './types';

/**
 * D-288: Guardix serves any organization. Its kind picks a vocabulary, and the vocabulary replaces the texts that
 * name school things (lessons, classrooms, teachers, students) with the words of that kind of organization.
 *
 * The console's dictionaries are written in the education vocabulary, so it has no entries. Another vocabulary lists,
 * per language, only the texts it words differently, keyed by the same English text as the dictionaries; a text it
 * does not list stays as it is. A new vocabulary is one more entry here and one more line in VOCABULARY_OF_KIND.
 */
export type Vocabulary = 'education' | 'workplace';

export const VOCABULARY_OF_KIND: Record<OrganizationKind, Vocabulary> = {
  school: 'education',
  college: 'education',
  company: 'workplace',
  government: 'workplace',
  other: 'workplace',
};

/** The vocabulary of an organization kind; education for none or an unknown one (as before D-288). */
export function vocabularyOf(kind: string | null | undefined): Vocabulary {
  return VOCABULARY_OF_KIND[kind as OrganizationKind] ?? 'education';
}

export type Overrides = Record<'en' | 'uz' | 'ru', Record<string, Entry>>;

/** Sessions instead of lessons, rooms instead of classrooms, supervisors and employees instead of teachers and students. */
const workplace: Overrides = {
  en: {
    'Classroom live view': 'Room live view',
    'Smart classroom': 'Smart room',
    'Website rules that follow the lesson timetable': 'Website rules that follow the work schedule',
    'A computer follows the nearest level that has a rule set: its own exception, then its group with the highest priority, its room (lessons first), its branch, and last the whole organization.':
      'A computer follows the nearest level that has a rule set: its own exception, then its group with the highest priority, its room (sessions first), its branch, and last the whole organization.',
    'Add lesson': 'Add session',
    'An administrator account can stop the agent. Students should use standard accounts.':
      'An administrator account can stop the agent. Employees should use standard accounts.',
    'At the end of each lesson': 'At the end of each session',
    'At the start of each lesson': 'At the start of each session',
    'Block distracting sites in a classroom, or allow only the sites of the lesson.':
      'Block distracting sites in a room, or allow only the sites needed for work.',
    'Branches and their classrooms. Each computer belongs to at most one room.':
      'Branches and their rooms. Each computer belongs to at most one room.',
    'Calm, focused classrooms on every school computer.': 'Calm, focused work on every computer of your organization.',
    'Chosen computers ring at the start and end of each lesson of their room’s timetable. A teacher’s computer or a corridor computer with speakers works well.':
      'Chosen computers ring at the start and end of each session of their room’s schedule. A supervisor’s computer or a corridor computer with speakers works well.',
    'Day of lesson {n}': 'Day of session {n}',
    'End of lesson {n}': 'End of session {n}',
    'Find games and other programs that should not be on school computers. Guardix only shows where they are installed; it does not block or remove them.':
      'Find games and other programs that should not be on work computers. Guardix only shows where they are installed; it does not block or remove them.',
    '(lesson)': '(session)',
    'Lesson {n}': 'Session {n}',
    'Lesson {n}: choose a rule set.': 'Session {n}: choose a rule set.',
    'Lesson {n} ({day} {start}–{end})': 'Session {n} ({day} {start}–{end})',
    Lessons: 'Sessions',
    'Lessons use this rule set. Change the timetables of their rooms first.':
      'Sessions use this rule set. Change the schedules of their rooms first.',
    'Lesson timetable': 'Work schedule',
    'Make sure no lesson or exam is running on {target}.': 'Make sure no meeting or presentation is running on {target}.',
    'Manage devices, rooms, website rules and lesson timetables of your organization from one console.':
      'Manage devices, rooms, website rules and work schedules of your organization from one console.',
    '{name} overlaps another lesson on the same day.': '{name} overlaps another session on the same day.',
    'No lessons. Add lessons to apply other website rules during them.':
      'No sessions. Add sessions to apply other website rules during them.',
    'Only the listed programs and Windows itself can run in the student’s session; every other program is closed. Linux computers support only blocking.':
      'Only the listed programs and Windows itself can run in the employee’s session; every other program is closed. Linux computers support only blocking.',
    '(outside lessons)': '(outside sessions)',
    'Outside lessons': 'Outside sessions',
    'Publish a website rule set first; a lesson applies one.': 'Publish a website rule set first; a session applies one.',
    'Remove lesson {n}': 'Remove session {n}',
    'Rule set of lesson {n}': 'Rule set of session {n}',
    'Send files such as lesson materials to computers, rooms or branches. They are saved in the Guardix folder; the agent checks the signed checksum and never runs a file.':
      'Send files such as work documents to computers, rooms or branches. They are saved in the Guardix folder; the agent checks the signed checksum and never runs a file.',
    'Start of lesson {n}': 'Start of session {n}',
    'Static groups collect devices, for example per classroom or department.':
      'Static groups collect devices, for example per room or department.',
    'Times are in {zone}. Lessons of one day may follow each other but not overlap.':
      'Times are in {zone}. Sessions of one day may follow each other but not overlap.',
    'Time zone of lesson timetables': 'Time zone of work schedules',
    'Website rules outside lessons:': 'Website rules outside sessions:',
    'When one lesson ends as the next begins, only the start rings. Times come from each room’s timetable, in the organization’s time zone.':
      'When one session ends as the next begins, only the start rings. Times come from each room’s schedule, in the organization’s time zone.',
    'Wins over groups, room, branch and organization, also during lessons.':
      'Wins over groups, room, branch and organization, also during sessions.',
    'Without a notice the standard one is shown: "The computer was locked by the teacher. Please look at the teacher."':
      'Without a notice the standard one is shown: "The computer was locked by the supervisor. Please look at the supervisor."',
  },
  uz: {
    'Classroom live view': "Xonani jonli kuzatish",
    'Smart classroom': 'Aqlli xona',
    'Website rules that follow the lesson timetable': 'Ish jadvaliga moslashadigan sayt qoidalari',
    'A computer follows the nearest level that has a rule set: its own exception, then its group with the highest priority, its room (lessons first), its branch, and last the whole organization.':
      "Kompyuter qoidalar to'plami bor eng yaqin darajaga amal qiladi: o'z istisnosi, so'ng eng yuqori ustuvorlikdagi guruhi, xonasi (avval seanslar), filiali va oxirida butun tashkilot.",
    'Add lesson': "Seans qo'shish",
    'An administrator account can stop the agent. Students should use standard accounts.':
      "Administrator hisobi agentni to'xtata oladi. Xodimlar oddiy hisoblardan foydalanishi kerak.",
    'At the end of each lesson': 'Har bir seans oxirida',
    'At the start of each lesson': 'Har bir seans boshida',
    'Block distracting sites in a classroom, or allow only the sites of the lesson.':
      "Xonada chalg'ituvchi saytlarni bloklang yoki faqat ish uchun kerakli saytlarga ruxsat bering.",
    'Branches and their classrooms. Each computer belongs to at most one room.':
      "Filiallar va ularning xonalari. Har bir kompyuter ko'pi bilan bitta xonaga tegishli.",
    'Calm, focused classrooms on every school computer.': 'Tashkilotingizning har bir kompyuterida tinch va diqqatli ish muhiti.',
    'Chosen computers ring at the start and end of each lesson of their room’s timetable. A teacher’s computer or a corridor computer with speakers works well.':
      "Tanlangan kompyuterlar o'z xonasi jadvalidagi har bir seans boshida va oxirida qo'ng'iroq chaladi. Rahbar kompyuteri yoki karnaylari bor yo'lak kompyuteri mos keladi.",
    'Day of lesson {n}': '{n}-seans kuni',
    'End of lesson {n}': '{n}-seans tugashi',
    'Find games and other programs that should not be on school computers. Guardix only shows where they are installed; it does not block or remove them.':
      "Ish kompyuterlarida bo'lmasligi kerak bo'lgan o'yinlar va boshqa dasturlarni toping. Guardix faqat ular qayerda o'rnatilganini ko'rsatadi; ularni bloklamaydi va o'chirmaydi.",
    '(lesson)': '(seans)',
    'Lesson {n}': '{n}-seans',
    'Lesson {n}: choose a rule set.': "{n}-seans: qoidalar to'plamini tanlang.",
    'Lesson {n} ({day} {start}–{end})': '{n}-seans ({day} {start}–{end})',
    Lessons: 'Seanslar',
    'Lessons use this rule set. Change the timetables of their rooms first.':
      "Bu qoidalar to'plamidan seanslar foydalanmoqda. Avval ularning xonalari jadvalini o'zgartiring.",
    'Lesson timetable': 'Ish jadvali',
    'Make sure no lesson or exam is running on {target}.': "{target} da majlis yoki taqdimot o'tmayotganiga ishonch hosil qiling.",
    'Manage devices, rooms, website rules and lesson timetables of your organization from one console.':
      'Tashkilotingizning qurilmalari, xonalari, sayt qoidalari va ish jadvallarini bitta konsoldan boshqaring.',
    '{name} overlaps another lesson on the same day.': '{name} shu kundagi boshqa seans bilan ustma-ust tushadi.',
    'No lessons. Add lessons to apply other website rules during them.':
      "Seanslar yo'q. Seans vaqtida boshqa sayt qoidalarini qo'llash uchun seanslarni qo'shing.",
    'Only the listed programs and Windows itself can run in the student’s session; every other program is closed. Linux computers support only blocking.':
      "Xodim seansida faqat ro'yxatdagi dasturlar va Windowsning o'zi ishlaydi; boshqa har qanday dastur yopiladi. Linux kompyuterlarida faqat bloklash ishlaydi.",
    '(outside lessons)': '(seansdan tashqari)',
    'Outside lessons': 'Seansdan tashqari',
    'Publish a website rule set first; a lesson applies one.':
      "Avval sayt qoidalari to'plamini e'lon qiling; seans shulardan birini qo'llaydi.",
    'Remove lesson {n}': "{n}-seansni o'chirish",
    'Rule set of lesson {n}': "{n}-seans qoidalar to'plami",
    'Send files such as lesson materials to computers, rooms or branches. They are saved in the Guardix folder; the agent checks the signed checksum and never runs a file.':
      "Ish hujjatlari kabi fayllarni kompyuterlar, xonalar yoki filiallarga yuboring. Ular Guardix papkasiga saqlanadi; agent imzolangan nazorat yig'indisini tekshiradi va faylni hech qachon ishga tushirmaydi.",
    'Start of lesson {n}': '{n}-seans boshlanishi',
    'Static groups collect devices, for example per classroom or department.':
      "Statik guruhlar qurilmalarni yig'adi, masalan, xona yoki bo'lim bo'yicha.",
    'Times are in {zone}. Lessons of one day may follow each other but not overlap.':
      "Vaqtlar {zone} bo'yicha. Bir kundagi seanslar ketma-ket kelishi mumkin, lekin ustma-ust tushmasligi kerak.",
    'Time zone of lesson timetables': 'Ish jadvallarining vaqt mintaqasi',
    'Website rules outside lessons:': 'Seansdan tashqari sayt qoidalari:',
    'When one lesson ends as the next begins, only the start rings. Times come from each room’s timetable, in the organization’s time zone.':
      "Bir seans tugashi bilan keyingisi boshlansa, faqat boshlanish qo'ng'irog'i chalinadi. Vaqtlar har bir xona jadvalidan, tashkilotning vaqt mintaqasida olinadi.",
    'Wins over groups, room, branch and organization, also during lessons.':
      "Guruhlar, xona, filial va tashkilotdan ustun turadi, seans vaqtida ham.",
    'Without a notice the standard one is shown: "The computer was locked by the teacher. Please look at the teacher."':
      "Xabar bo'lmasa, standart xabar ko'rsatiladi: \"Kompyuterni rahbar qulfladi. Iltimos, rahbarga qarang.\"",
  },
  ru: {
    'Classroom live view': 'Кабинет в реальном времени',
    'Smart classroom': 'Умный кабинет',
    'Website rules that follow the lesson timetable': 'Правила для сайтов, которые работают по рабочему расписанию',
    'A computer follows the nearest level that has a rule set: its own exception, then its group with the highest priority, its room (lessons first), its branch, and last the whole organization.':
      'Компьютер следует ближайшему уровню с набором правил: своему исключению, затем группе с наивысшим приоритетом, кабинету (сначала сеансы), филиалу и в последнюю очередь всей организации.',
    'Add lesson': 'Добавить сеанс',
    'An administrator account can stop the agent. Students should use standard accounts.':
      'Учётная запись администратора может остановить агента. Сотрудникам следует работать под обычными учётными записями.',
    'At the end of each lesson': 'В конце каждого сеанса',
    'At the start of each lesson': 'В начале каждого сеанса',
    'Block distracting sites in a classroom, or allow only the sites of the lesson.':
      'Блокируйте отвлекающие сайты в кабинете или разрешите только сайты, нужные для работы.',
    'Branches and their classrooms. Each computer belongs to at most one room.':
      'Филиалы и их кабинеты. Каждый компьютер относится не более чем к одному кабинету.',
    'Calm, focused classrooms on every school computer.': 'Спокойная работа без отвлечений на каждом компьютере организации.',
    'Chosen computers ring at the start and end of each lesson of their room’s timetable. A teacher’s computer or a corridor computer with speakers works well.':
      'Выбранные компьютеры звонят в начале и в конце каждого сеанса по расписанию своего кабинета. Подойдёт компьютер руководителя или компьютер в коридоре с колонками.',
    'Day of lesson {n}': 'День сеанса {n}',
    'End of lesson {n}': 'Конец сеанса {n}',
    'Find games and other programs that should not be on school computers. Guardix only shows where they are installed; it does not block or remove them.':
      'Находите игры и другие программы, которым не место на рабочих компьютерах. Guardix только показывает, где они установлены, но не блокирует и не удаляет их.',
    '(lesson)': '(сеанс)',
    'Lesson {n}': 'Сеанс {n}',
    'Lesson {n}: choose a rule set.': 'Сеанс {n}: выберите набор правил.',
    'Lesson {n} ({day} {start}–{end})': 'Сеанс {n} ({day} {start}–{end})',
    Lessons: 'Сеансы',
    'Lessons use this rule set. Change the timetables of their rooms first.':
      'Этот набор правил используют сеансы. Сначала измените расписания их кабинетов.',
    'Lesson timetable': 'Рабочее расписание',
    'Make sure no lesson or exam is running on {target}.': 'Убедитесь, что на {target} не идёт совещание или презентация.',
    'Manage devices, rooms, website rules and lesson timetables of your organization from one console.':
      'Управляйте устройствами, кабинетами, правилами для сайтов и рабочим расписанием организации из одной консоли.',
    '{name} overlaps another lesson on the same day.': '{name} пересекается с другим сеансом в тот же день.',
    'No lessons. Add lessons to apply other website rules during them.':
      'Сеансов нет. Добавьте сеансы, чтобы во время них применялись другие правила для сайтов.',
    'Only the listed programs and Windows itself can run in the student’s session; every other program is closed. Linux computers support only blocking.':
      'В сеансе сотрудника работают только программы из списка и сама Windows; любая другая программа закрывается. На компьютерах с Linux доступна только блокировка.',
    '(outside lessons)': '(вне сеансов)',
    'Outside lessons': 'Вне сеансов',
    'Publish a website rule set first; a lesson applies one.':
      'Сначала опубликуйте набор правил для сайтов; сеанс применяет один из них.',
    'Remove lesson {n}': 'Удалить сеанс {n}',
    'Rule set of lesson {n}': 'Набор правил сеанса {n}',
    'Send files such as lesson materials to computers, rooms or branches. They are saved in the Guardix folder; the agent checks the signed checksum and never runs a file.':
      'Отправляйте файлы, например рабочие документы, на компьютеры, в кабинеты или филиалы. Они сохраняются в папку Guardix; агент проверяет подписанную контрольную сумму и никогда не запускает файл.',
    'Start of lesson {n}': 'Начало сеанса {n}',
    'Static groups collect devices, for example per classroom or department.':
      'Статические группы собирают устройства, например по кабинетам или отделам.',
    'Times are in {zone}. Lessons of one day may follow each other but not overlap.':
      'Время указано в {zone}. Сеансы одного дня могут идти друг за другом, но не пересекаться.',
    'Time zone of lesson timetables': 'Часовой пояс рабочего расписания',
    'Website rules outside lessons:': 'Правила для сайтов вне сеансов:',
    'When one lesson ends as the next begins, only the start rings. Times come from each room’s timetable, in the organization’s time zone.':
      'Если один сеанс заканчивается, когда начинается следующий, звучит только начало. Время берётся из расписания каждого кабинета в часовом поясе организации.',
    'Wins over groups, room, branch and organization, also during lessons.':
      'Важнее групп, кабинета, филиала и организации, в том числе во время сеансов.',
    'Without a notice the standard one is shown: "The computer was locked by the teacher. Please look at the teacher."':
      'Без сообщения показывается стандартное: «Компьютер заблокирован руководителем. Пожалуйста, посмотрите на руководителя».',
  },
};

export const VOCABULARIES: Record<Vocabulary, Overrides | null> = { education: null, workplace };
