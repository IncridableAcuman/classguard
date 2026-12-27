import type { Part } from '../types';

/** The server's TLS certificates on the Operations page (map 13.14, D-255). */
const part: Part = {
  uz: {
    'TLS certificates': 'TLS sertifikatlari',
    'Valid until': 'Amal qilish muddati',
    'Loaded': 'Yuklangan',
    'Last change': "Oxirgi o'zgarish",
    'Agent address': 'Agent manzili',
    'Console address': 'Konsol manzili',
    '{count} days left': '{count} kun qoldi',
    'Refused: {reason}': 'Rad etildi: {reason}',
    'In use': 'Ishlatilmoqda',
    'Replace the certificate and key files in place: the server checks them every minute and loads a valid pair without a restart. A refused pair is not used; the earlier certificate keeps serving.':
      "Sertifikat va kalit fayllarini o'z joyida almashtiring: server ularni har daqiqada tekshiradi va to'g'ri juftlikni qayta ishga tushirmasdan yuklaydi. Rad etilgan juftlik ishlatilmaydi, avvalgi sertifikat ishlashda davom etadi.",
    'the key file is readable by others or not owned by the server account':
      "kalit faylini boshqalar o'qiy oladi yoki u server hisobiga tegishli emas",
    'the files cannot be read': "fayllarni o'qib bo'lmaydi",
    'the files are not a PEM certificate and key': 'fayllar PEM sertifikat va kalit emas',
    'the key does not belong to the certificate': 'kalit sertifikatga tegishli emas',
    'the certificate has expired': "sertifikat muddati o'tgan",
    'the certificate is not valid yet': 'sertifikat hali amal qilmaydi',
    'the certificate does not name the agent address': "sertifikatda agent manzili ko'rsatilmagan",
    'the server could not load them': 'server ularni yuklay olmadi',
  },
  ru: {
    'TLS certificates': 'Сертификаты TLS',
    'Valid until': 'Действует до',
    'Loaded': 'Загружен',
    'Last change': 'Последнее изменение',
    'Agent address': 'Адрес агентов',
    'Console address': 'Адрес консоли',
    '{count} days left': ['Остался {count} день', 'Осталось {count} дня', 'Осталось {count} дней'],
    'Refused: {reason}': 'Отклонено: {reason}',
    'In use': 'Используется',
    'Replace the certificate and key files in place: the server checks them every minute and loads a valid pair without a restart. A refused pair is not used; the earlier certificate keeps serving.':
      'Замените файлы сертификата и ключа на месте: сервер проверяет их каждую минуту и загружает правильную пару без перезапуска. Отклонённая пара не используется, прежний сертификат продолжает работать.',
    'the key file is readable by others or not owned by the server account':
      'файл ключа доступен другим или не принадлежит учётной записи сервера',
    'the files cannot be read': 'файлы не читаются',
    'the files are not a PEM certificate and key': 'файлы не являются сертификатом и ключом PEM',
    'the key does not belong to the certificate': 'ключ не подходит к сертификату',
    'the certificate has expired': 'срок действия сертификата истёк',
    'the certificate is not valid yet': 'сертификат ещё не действует',
    'the certificate does not name the agent address': 'в сертификате нет адреса агентов',
    'the server could not load them': 'сервер не смог их загрузить',
  },
};

export default part;
