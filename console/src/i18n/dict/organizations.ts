import type { Part } from '../types';

/** The Platform Operator's Organizations page: list, creation with the first owner (D-232), suspension. */
const part: Part = {
  uz: {
    Suspended: "To'xtatilgan",
    'Customer organizations. You see their names and state only, never their users, computers or rules.':
      "Mijoz tashkilotlari. Siz faqat ularning nomi va holatini ko'rasiz, foydalanuvchilari, kompyuterlari va qoidalarini hech qachon ko'rmaysiz.",
    'Loading organizations': 'Tashkilotlar yuklanmoqda',
    'Create the first organization above.': 'Birinchi tashkilotni yuqorida yarating.',
    'Features…': 'Imkoniyatlar…',
    'Suspend {name}': "{name} ni to'xtatish",
    'Reactivate {name}': '{name} ni qayta faollashtirish',
    'Suspend…': "To'xtatish…",
    'Reactivate…': 'Qayta faollashtirish…',
    'Give the organization a name (at most 200 characters).': 'Tashkilotga nom bering (ko\'pi bilan 200 belgi).',
    'The sign-in name has 3 to 40 small letters, digits or hyphens. It can never be changed.':
      "Kirish nomi 3 dan 40 gacha kichik harf, raqam yoki chiziqchadan iborat. Uni hech qachon o'zgartirib bo'lmaydi.",
    'Enter the e-mail address of the first owner.': 'Birinchi egasining elektron pochta manzilini kiriting.',
    'Enter the name of the first owner.': 'Birinchi egasining ismini kiriting.',
    'Organization {name} created.': '{name} tashkiloti yaratildi.',
    'This sign-in name is already used.': 'Bu kirish nomi allaqachon band.',
    'Check the field {field}.': '{field} maydonini tekshiring.',
    'Create organization': 'Tashkilot yaratish',
    'New organization': 'Yangi tashkilot',
    'Sign-in name (never changes)': "Kirish nomi (hech qachon o'zgarmaydi)",
    'E-mail of the first owner': 'Birinchi egasining elektron pochtasi',
    'Name of the first owner': 'Birinchi egasining ismi',
    'Recovery contact (optional)': 'Tiklash uchun aloqa (ixtiyoriy)',
    'Sign-in details of the first owner': "Birinchi egasining kirish ma'lumotlari",
    'Give these to the owner privately. At the first sign-in they set up the authenticator and choose their own password.':
      "Bularni egasiga shaxsan bering. Birinchi kirishda u autentifikatorni sozlaydi va o'z parolini tanlaydi.",
    "Give a reason (at most 500 characters). It is kept in the logs; the organization's users do not see it.":
      "Sababni yozing (ko'pi bilan 500 belgi). U jurnallarda saqlanadi; tashkilot foydalanuvchilari uni ko'rmaydi.",
    '{name} suspended.': "{name} to'xtatildi.",
    '{name} reactivated.': '{name} qayta faollashtirildi.',
    'The organization is already in this state.': 'Tashkilot allaqachon shu holatda.',
    'Its users cannot sign in and its computers are refused until you reactivate it. Nothing is deleted.':
      "Qayta faollashtirmaguningizcha uning foydalanuvchilari tizimga kira olmaydi, kompyuterlari rad etiladi. Hech narsa o'chirilmaydi.",
    'Its users can sign in again and its computers connect again.':
      'Uning foydalanuvchilari yana tizimga kira oladi, kompyuterlari yana ulanadi.',
    Reason: 'Sabab',
    'Suspend organization': "Tashkilotni to'xtatish",
    'Reactivate organization': 'Tashkilotni qayta faollashtirish',
  },
  ru: {
    Suspended: 'Приостановлена',
    'Customer organizations. You see their names and state only, never their users, computers or rules.':
      'Организации-клиенты. Вы видите только их названия и состояние, но никогда не видите их пользователей, компьютеры и правила.',
    'Loading organizations': 'Загрузка организаций',
    'Create the first organization above.': 'Создайте первую организацию выше.',
    'Features…': 'Функции…',
    'Suspend {name}': 'Приостановить {name}',
    'Reactivate {name}': 'Возобновить {name}',
    'Suspend…': 'Приостановить…',
    'Reactivate…': 'Возобновить…',
    'Give the organization a name (at most 200 characters).': 'Укажите название организации (не более 200 символов).',
    'The sign-in name has 3 to 40 small letters, digits or hyphens. It can never be changed.':
      'Имя для входа состоит из 3–40 строчных букв, цифр или дефисов. Его нельзя изменить.',
    'Enter the e-mail address of the first owner.': 'Введите адрес электронной почты первого владельца.',
    'Enter the name of the first owner.': 'Введите имя первого владельца.',
    'Organization {name} created.': 'Организация {name} создана.',
    'This sign-in name is already used.': 'Это имя для входа уже занято.',
    'Check the field {field}.': 'Проверьте поле {field}.',
    'Create organization': 'Создать организацию',
    'New organization': 'Новая организация',
    'Sign-in name (never changes)': 'Имя для входа (не меняется)',
    'E-mail of the first owner': 'Эл. почта первого владельца',
    'Name of the first owner': 'Имя первого владельца',
    'Recovery contact (optional)': 'Контакт для восстановления (необязательно)',
    'Sign-in details of the first owner': 'Данные для входа первого владельца',
    'Give these to the owner privately. At the first sign-in they set up the authenticator and choose their own password.':
      'Передайте их владельцу лично. При первом входе он настроит приложение-аутентификатор и выберет свой пароль.',
    "Give a reason (at most 500 characters). It is kept in the logs; the organization's users do not see it.":
      'Укажите причину (не более 500 символов). Она сохраняется в журналах; пользователи организации её не видят.',
    '{name} suspended.': '{name}: приостановлена.',
    '{name} reactivated.': '{name}: возобновлена.',
    'The organization is already in this state.': 'Организация уже в этом состоянии.',
    'Its users cannot sign in and its computers are refused until you reactivate it. Nothing is deleted.':
      'Пока вы её не возобновите, её пользователи не смогут войти, а компьютеры будут отклоняться. Ничего не удаляется.',
    'Its users can sign in again and its computers connect again.':
      'Её пользователи снова смогут входить, а компьютеры — подключаться.',
    Reason: 'Причина',
    'Suspend organization': 'Приостановить организацию',
    'Reactivate organization': 'Возобновить организацию',
  },
};

export default part;
