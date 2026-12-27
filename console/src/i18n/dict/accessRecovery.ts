import type { Part } from '../types';

/** Access recovery by the Platform Operator and the recovery contact (FR-IAM-006, D-247; AccessRecovery, NoticeBell). */
const part: Part = {
  uz: {
    'Access recoveries': 'Kirishni tiklashlar',
    'Access recovery…': 'Kirishni tiklash…',
    'Access recovery of {name}': '{name}: kirishni tiklash',
    'A recovery needs a recorded recovery contact that was not changed in the last 7 days.':
      "Tiklash uchun so'nggi 7 kunda o'zgartirilmagan, qayd etilgan tiklash aloqasi kerak.",
    'A recovery of this owner is already open.': 'Bu ega uchun tiklash allaqachon ochiq.',
    '{by} stopped the access recovery of {email}.': "{by} {email} uchun kirishni tiklashni to'xtatdi.",
    'Can be completed from {time} ({hours} hours of waiting).': '{time} dan yakunlanishi mumkin ({hours} soat kutish).',
    'Changed recently: it is used from {time}.': "Yaqinda o'zgartirildi: u {time} dan ishlatiladi.",
    'changed recently; usable from {time}': "yaqinda o'zgartirildi; {time} dan ishlatish mumkin",
    'Completed': 'Yakunlangan',
    'E-mail address of the owner': 'Eganing elektron pochta manzili',
    "Enter the owner's e-mail address and how you checked the identity.":
      "Eganing elektron pochta manzilini va shaxsni qanday tekshirganingizni kiriting.",
    'Finished {time}': 'Tugadi: {time}',
    'Finished {time} by {by}': 'Tugadi: {time}, {by}',
    'Give it to the owner through the recovery contact only. It works from {time}; it is shown only this once.':
      "Uni egaga faqat tiklash aloqasi orqali bering. U {time} dan ishlaydi; faqat shu bir marta ko'rsatiladi.",
    'How you reached the contact and checked the identity': "Aloqaga qanday chiqdingiz va shaxsni qanday tekshirdingiz",
    'If every owner loses access, the Platform Operator checks the identity through this contact (for example a phone number and a name) before an access recovery. A changed contact is used only 7 days later.':
      "Agar barcha egalar kirish imkonini yo'qotsa, platforma operatori kirishni tiklashdan oldin shaxsni shu aloqa orqali tekshiradi (masalan, telefon raqami va ism). O'zgartirilgan aloqa faqat 7 kundan keyin ishlatiladi.",
    'If you did not expect this recovery, stop it: nobody can use it then.':
      "Agar bu tiklashni kutmagan bo'lsangiz, uni to'xtating: shunda undan hech kim foydalana olmaydi.",
    'Loading access recovery': 'Kirishni tiklash yuklanmoqda',
    'Loading recovery contact': 'Tiklash aloqasi yuklanmoqda',
    'lost: {what}': "yo'qolgan: {what}",
    'No active owner of this organization has this e-mail address.':
      "Bu tashkilotning hech bir faol egasida bunday elektron pochta manzili yo'q.",
    'Not recorded': 'Qayd etilmagan',
    'One-time recovery code for {email}': '{email} uchun bir martalik tiklash kodi',
    'password': 'parol',
    'password and second factor': 'parol va ikkinchi omil',
    'Password and second factor': 'Parol va ikkinchi omil',
    'Ready to use': 'Foydalanishga tayyor',
    'Recoveries': 'Tiklashlar',
    'Recovery contact': 'Tiklash aloqasi',
    'Recovery contact saved.': 'Tiklash aloqasi saqlandi.',
    'second factor': 'ikkinchi omil',
    'Started {time} by {by}; reason: {reason}': 'Boshlandi: {time}, {by}; sabab: {reason}',
    'Starting…': 'Boshlanmoqda…',
    'Start the recovery for {email}? Every user of the organization is told. Press Start again to confirm.':
      "{email} uchun tiklash boshlansinmi? Tashkilotning har bir foydalanuvchisiga xabar beriladi. Tasdiqlash uchun yana Boshlash tugmasini bosing.",
    'Stop': "To'xtatish",
    'Stopped': "To'xtatilgan",
    'Stop the access recovery of {email}': "{email} uchun kirishni tiklashni to'xtatish",
    'The access recovery of {email} was completed (lost: {lost}).': "{email} uchun kirishni tiklash yakunlandi (yo'qolgan: {lost}).",
    'The access recovery of {email} was stopped.': "{email} uchun kirishni tiklash to'xtatildi.",
    'The organization has no recovery contact.': "Tashkilotda tiklash aloqasi yo'q.",
    'The owner signs in with the own password and types this code in place of the authenticator code, then sets up a new authenticator.':
      "Ega o'z paroli bilan kiradi va autentifikator kodi o'rniga shu kodni yozadi, so'ng yangi autentifikatorni sozlaydi.",
    'The owner signs in with this code as the password, then chooses an own password.':
      "Ega shu kodni parol sifatida yozib kiradi, so'ng o'z parolini tanlaydi.",
    'the Platform Operator': 'platforma operatori',
    'The Platform Operator started an access recovery for the owner {email} (lost: {lost}). Reason: {reason}. Contact used: {contact}. It can be completed from {time}; any owner can stop it on the Organization page.':
      "Platforma operatori {email} egasi uchun kirishni tiklashni boshladi (yo'qolgan: {lost}). Sabab: {reason}. Foydalanilgan aloqa: {contact}. U {time} dan yakunlanishi mumkin; istalgan ega uni Tashkilot sahifasida to'xtata oladi.",
    'The recovery contact was changed less than 7 days ago.': "Tiklash aloqasi 7 kundan kamroq vaqt oldin o'zgartirilgan.",
    'The waiting time has passed; the owner can now use the code at sign-in.':
      "Kutish vaqti o'tdi; endi ega kirishda koddan foydalanishi mumkin.",
    'Use this only when no other owner of the organization can help. Every user of the organization is told, and any owner can stop it while it waits.':
      "Buni faqat tashkilotning boshqa hech bir egasi yordam bera olmaganda ishlating. Tashkilotning har bir foydalanuvchisiga xabar beriladi va kutish vaqtida istalgan ega uni to'xtata oladi.",
    'What was lost': "Nima yo'qolgan",
  },
  ru: {
    'Access recoveries': 'Восстановления доступа',
    'Access recovery…': 'Восстановление доступа…',
    'Access recovery of {name}': 'Восстановление доступа: {name}',
    'A recovery needs a recorded recovery contact that was not changed in the last 7 days.':
      'Для восстановления нужен записанный контакт восстановления, который не менялся последние 7 дней.',
    'A recovery of this owner is already open.': 'Восстановление для этого владельца уже открыто.',
    '{by} stopped the access recovery of {email}.': '{by} остановил(а) восстановление доступа {email}.',
    'Can be completed from {time} ({hours} hours of waiting).': 'Можно завершить с {time} (ожидание {hours} ч).',
    'Changed recently: it is used from {time}.': 'Недавно изменён: используется с {time}.',
    'changed recently; usable from {time}': 'недавно изменён; можно использовать с {time}',
    'Completed': 'Завершено',
    'E-mail address of the owner': 'Адрес электронной почты владельца',
    "Enter the owner's e-mail address and how you checked the identity.":
      'Введите адрес электронной почты владельца и то, как вы проверили личность.',
    'Finished {time}': 'Завершено {time}',
    'Finished {time} by {by}': 'Завершено {time}: {by}',
    'Give it to the owner through the recovery contact only. It works from {time}; it is shown only this once.':
      'Передайте его владельцу только через контакт восстановления. Он действует с {time}; показывается только один раз.',
    'How you reached the contact and checked the identity': 'Как вы связались с контактом и проверили личность',
    'If every owner loses access, the Platform Operator checks the identity through this contact (for example a phone number and a name) before an access recovery. A changed contact is used only 7 days later.':
      'Если все владельцы потеряют доступ, оператор платформы перед восстановлением доступа проверит личность через этот контакт (например, номер телефона и имя). Изменённый контакт используется только через 7 дней.',
    'If you did not expect this recovery, stop it: nobody can use it then.':
      'Если вы не ожидали этого восстановления, остановите его: тогда им никто не сможет воспользоваться.',
    'Loading access recovery': 'Загрузка восстановления доступа',
    'Loading recovery contact': 'Загрузка контакта восстановления',
    'lost: {what}': 'утрачено: {what}',
    'No active owner of this organization has this e-mail address.':
      'Ни у одного активного владельца этой организации нет такого адреса электронной почты.',
    'Not recorded': 'Не записан',
    'One-time recovery code for {email}': 'Одноразовый код восстановления для {email}',
    'password': 'пароль',
    'password and second factor': 'пароль и второй фактор',
    'Password and second factor': 'Пароль и второй фактор',
    'Ready to use': 'Готово к использованию',
    'Recoveries': 'Восстановления',
    'Recovery contact': 'Контакт восстановления',
    'Recovery contact saved.': 'Контакт восстановления сохранён.',
    'second factor': 'второй фактор',
    'Started {time} by {by}; reason: {reason}': 'Начато {time}: {by}; причина: {reason}',
    'Starting…': 'Запуск…',
    'Start the recovery for {email}? Every user of the organization is told. Press Start again to confirm.':
      'Начать восстановление для {email}? Каждый пользователь организации получит уведомление. Нажмите «Начать» ещё раз для подтверждения.',
    'Stop': 'Остановить',
    'Stopped': 'Остановлено',
    'Stop the access recovery of {email}': 'Остановить восстановление доступа {email}',
    'The access recovery of {email} was completed (lost: {lost}).': 'Восстановление доступа {email} завершено (утрачено: {lost}).',
    'The access recovery of {email} was stopped.': 'Восстановление доступа {email} остановлено.',
    'The organization has no recovery contact.': 'У организации нет контакта восстановления.',
    'The owner signs in with the own password and types this code in place of the authenticator code, then sets up a new authenticator.':
      'Владелец входит со своим паролем и вводит этот код вместо кода аутентификатора, затем настраивает новый аутентификатор.',
    'The owner signs in with this code as the password, then chooses an own password.':
      'Владелец входит, указав этот код как пароль, затем выбирает собственный пароль.',
    'the Platform Operator': 'оператор платформы',
    'The Platform Operator started an access recovery for the owner {email} (lost: {lost}). Reason: {reason}. Contact used: {contact}. It can be completed from {time}; any owner can stop it on the Organization page.':
      'Оператор платформы начал восстановление доступа владельца {email} (утрачено: {lost}). Причина: {reason}. Использованный контакт: {contact}. Его можно завершить с {time}; любой владелец может остановить его на странице «Организация».',
    'The recovery contact was changed less than 7 days ago.': 'Контакт восстановления изменён менее 7 дней назад.',
    'The waiting time has passed; the owner can now use the code at sign-in.':
      'Время ожидания прошло; теперь владелец может использовать код при входе.',
    'Use this only when no other owner of the organization can help. Every user of the organization is told, and any owner can stop it while it waits.':
      'Используйте это, только когда никто из других владельцев организации не может помочь. Каждый пользователь организации получит уведомление, и любой владелец может остановить восстановление во время ожидания.',
    'What was lost': 'Что утрачено',
  },
};

export default part;
