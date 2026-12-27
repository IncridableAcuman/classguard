import type { Part } from '../types';

/** Agent removal code on the device page (map 6.15, D-267). */
const part: Part = {
  uz: {
    'The server has no rules signing key yet, so the computer could not check a removal code.':
      "Serverda hali qoidalarni imzolash kaliti yo'q, shuning uchun kompyuter o'chirish kodini tekshira olmaydi.",
    'This computer is revoked or retired; it has no agent to remove.':
      "Bu kompyuter bekor qilingan yoki foydalanishdan chiqarilgan; unda o'chiriladigan agent yo'q.",
    'Removal code cancelled. The computer drops it with its next contact.':
      "O'chirish kodi bekor qilindi. Kompyuter uni keyingi aloqada o'chirib tashlaydi.",
    'Agent removal': "Agentni o'chirish",
    'New removal code': "Yangi o'chirish kodi",
    'Create removal code': "O'chirish kodini yaratish",
    'The agent can be removed from this computer only with a one-time removal code. The code reaches the computer with its next contact, so the computer must be online once after you create it.':
      "Agentni bu kompyuterdan faqat bir martalik o'chirish kodi bilan o'chirish mumkin. Kod kompyuterga keyingi aloqada yetib boradi, shuning uchun kod yaratilgandan keyin kompyuter bir marta onlayn bo'lishi kerak.",
    'Loading the removal code': "O'chirish kodi yuklanmoqda",
    'Copy this code now. It is shown only this once and allows removing the agent from this computer until {time}.':
      "Kodni hozir nusxalab oling. U faqat bir marta ko'rsatiladi va {time} gacha agentni shu kompyuterdan o'chirishga ruxsat beradi.",
    'Removal code': "O'chirish kodi",
    'On Windows, as an administrator, with the installer file:': "Windows'da, administrator sifatida, o'rnatuvchi fayli bilan:",
    'Windows removal command': "Windows uchun o'chirish buyrug'i",
    'On Linux:': "Linux'da:",
    'Linux removal command': "Linux uchun o'chirish buyrug'i",
    'A removal code is open until {time} (created by {name}).': "O'chirish kodi {time} gacha amal qiladi (yaratdi: {name}).",
    'Cancel code': 'Kodni bekor qilish',
    'No removal code is open.': "Amaldagi o'chirish kodi yo'q.",
  },
  ru: {
    'The server has no rules signing key yet, so the computer could not check a removal code.':
      'На сервере ещё нет ключа подписи правил, поэтому компьютер не сможет проверить код удаления.',
    'This computer is revoked or retired; it has no agent to remove.':
      'Компьютер отозван или выведен из эксплуатации; агента для удаления нет.',
    'Removal code cancelled. The computer drops it with its next contact.':
      'Код удаления отменён. Компьютер удалит его при следующей связи.',
    'Agent removal': 'Удаление агента',
    'New removal code': 'Новый код удаления',
    'Create removal code': 'Создать код удаления',
    'The agent can be removed from this computer only with a one-time removal code. The code reaches the computer with its next contact, so the computer must be online once after you create it.':
      'Агент можно удалить с этого компьютера только с одноразовым кодом удаления. Код поступает на компьютер при следующей связи, поэтому после создания кода компьютер должен хотя бы раз выйти в сеть.',
    'Loading the removal code': 'Загрузка кода удаления',
    'Copy this code now. It is shown only this once and allows removing the agent from this computer until {time}.':
      'Скопируйте код сейчас. Он показывается только один раз и разрешает удалить агент с этого компьютера до {time}.',
    'Removal code': 'Код удаления',
    'On Windows, as an administrator, with the installer file:': 'В Windows от имени администратора, с файлом установщика:',
    'Windows removal command': 'Команда удаления для Windows',
    'On Linux:': 'В Linux:',
    'Linux removal command': 'Команда удаления для Linux',
    'A removal code is open until {time} (created by {name}).': 'Код удаления действует до {time} (создал: {name}).',
    'Cancel code': 'Отменить код',
    'No removal code is open.': 'Действующего кода удаления нет.',
  },
};

export default part;
