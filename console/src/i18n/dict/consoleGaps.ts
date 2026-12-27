import type { Part } from '../types';

/**
 * Console-only requirement gaps of map section 20: audit filter by person and target (FR-AUD-003), dashboard history
 * lines (D-211), own second factor (FR-IAM-006) and the owner reset of another user's second factor (FR-IAM-006/1).
 */
const part: Part = {
  uz: {
    'Narrowed to': 'Filtrlangan',
    'Who: {name}': 'Kim: {name}',
    'Show records of everyone': "Hammaning yozuvlarini ko'rsatish",
    'What: {name}': 'Nima: {name}',
    'Show records of every target': "Barcha obyektlar bo'yicha yozuvlarni ko'rsatish",
    'Only this': 'Faqat shu',
    'Only records by {name}': 'Faqat {name} yozuvlari',
    'Only records about {name}': "Faqat {name} haqidagi yozuvlar",
    'Active and online': 'Faol va onlayn',
    'Computers with unwanted software': "Keraksiz dasturi bor kompyuterlar",
    'New recovery codes created. The old ones no longer work.':
      'Yangi tiklash kodlari yaratildi. Eskilari endi ishlamaydi.',
    'Set up': 'Sozlangan',
    'Not set up': 'Sozlanmagan',
    'A code from an authenticator app at sign-in. Recovery codes sign you in once each if you lose the phone.':
      "Kirishda autentifikator ilovasidan kod. Telefonni yo'qotsangiz, har bir tiklash kodi bir marta kirishga imkon beradi.",
    'Loading the second factor': 'Ikkinchi bosqich yuklanmoqda',
    'You set up the authenticator at your next sign-in.': 'Autentifikatorni keyingi kirishda sozlaysiz.',
    'Set up on': 'Sozlangan sana',
    'Recovery codes left': 'Qolgan tiklash kodlari',
    'Only a few recovery codes are left. Create new ones and keep them somewhere safe.':
      'Tiklash kodlari kam qoldi. Yangilarini yarating va xavfsiz joyda saqlang.',
    'They are shown only now; store them somewhere safe.': "Ular faqat hozir ko'rsatiladi; xavfsiz joyda saqlang.",
    'Create 10 new recovery codes? The codes you have now stop working.':
      "10 ta yangi tiklash kodi yaratilsinmi? Hozirgi kodlaringiz ishlamay qoladi.",
    'Create new codes': 'Yangi kodlar yaratish',
    'New recovery codes…': 'Yangi tiklash kodlari…',
    'Second factor of {name} reset. Their sessions ended; at the next sign-in they set up the authenticator again.':
      "{name} ning ikkinchi bosqichi bekor qilindi. Seanslari yakunlandi; keyingi kirishda autentifikatorni qayta sozlaydi.",
    'Reset the second factor of {name}? Their authenticator and recovery codes stop working, every session ends, and they set up a new authenticator at the next sign-in.':
      "{name} ning ikkinchi bosqichi bekor qilinsinmi? Autentifikatori va tiklash kodlari ishlamay qoladi, barcha seanslari yakunlanadi va keyingi kirishda yangi autentifikator sozlaydi.",
    'Lost the phone': "Telefonini yo'qotgan",
    'Resetting…': 'Bekor qilinmoqda…',
    'Reset second factor': 'Ikkinchi bosqichni bekor qilish',
    'Reset second factor…': 'Ikkinchi bosqichni bekor qilish…',
  },
  ru: {
    'Narrowed to': 'Отбор',
    'Who: {name}': 'Кто: {name}',
    'Show records of everyone': 'Показать записи всех',
    'What: {name}': 'Что: {name}',
    'Show records of every target': 'Показать записи по всем объектам',
    'Only this': 'Только это',
    'Only records by {name}': 'Только записи {name}',
    'Only records about {name}': 'Только записи о {name}',
    'Active and online': 'Активные и в сети',
    'Computers with unwanted software': 'Компьютеры с нежелательными программами',
    'New recovery codes created. The old ones no longer work.':
      'Созданы новые коды восстановления. Старые больше не действуют.',
    'Set up': 'Настроен',
    'Not set up': 'Не настроен',
    'A code from an authenticator app at sign-in. Recovery codes sign you in once each if you lose the phone.':
      'Код из приложения-аутентификатора при входе. Если вы потеряете телефон, каждый код восстановления позволяет войти один раз.',
    'Loading the second factor': 'Загрузка второго фактора',
    'You set up the authenticator at your next sign-in.': 'Вы настроите аутентификатор при следующем входе.',
    'Set up on': 'Дата настройки',
    'Recovery codes left': 'Осталось кодов восстановления',
    'Only a few recovery codes are left. Create new ones and keep them somewhere safe.':
      'Кодов восстановления осталось мало. Создайте новые и храните их в надёжном месте.',
    'They are shown only now; store them somewhere safe.': 'Они показываются только сейчас; сохраните их в надёжном месте.',
    'Create 10 new recovery codes? The codes you have now stop working.':
      'Создать 10 новых кодов восстановления? Текущие коды перестанут действовать.',
    'Create new codes': 'Создать новые коды',
    'New recovery codes…': 'Новые коды восстановления…',
    'Second factor of {name} reset. Their sessions ended; at the next sign-in they set up the authenticator again.':
      'Второй фактор пользователя {name} сброшен. Его сеансы завершены; при следующем входе он снова настроит аутентификатор.',
    'Reset the second factor of {name}? Their authenticator and recovery codes stop working, every session ends, and they set up a new authenticator at the next sign-in.':
      'Сбросить второй фактор пользователя {name}? Его аутентификатор и коды восстановления перестанут действовать, все сеансы завершатся, а при следующем входе он настроит новый аутентификатор.',
    'Lost the phone': 'Потерян телефон',
    'Resetting…': 'Сброс…',
    'Reset second factor': 'Сбросить второй фактор',
    'Reset second factor…': 'Сбросить второй фактор…',
  },
};

export default part;
