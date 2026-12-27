import type { Part } from '../types';

/** Key change of the rules signing key (map 7.17, D-249; RulesKeyCard on the Operations page). */
const part: Part = {
  uz: {
    'Active computers that name no keys': "Kalitlarini aytmaydigan faol kompyuterlar",
    'Already trust the next key': 'Keyingi kalitga allaqachon ishonadi',
    'Computers seen in 7 days': "7 kunda ko'rilgan kompyuterlar",
    'Every computer knows the next key. Make it the current key in the server settings and remove the old one; computers switch at their next rules.':
      "Har bir kompyuter keyingi kalitni biladi. Server sozlamalarida uni joriy kalit qiling va eskisini olib tashlang; kompyuterlar navbatdagi qoidalarda o'tadi.",
    'Next key': 'Keyingi kalit',
    'none (no key change under way)': "yo'q (kalit almashtirilmayapti)",
    'No rules signing key is configured: computers get no website rules.':
      "Qoidalarni imzolash kaliti sozlanmagan: kompyuterlar sayt qoidalarini olmaydi.",
    'not yet': 'hali emas',
    'ready to switch': "o'tishga tayyor",
    'Rules signing key': 'Qoidalarni imzolash kaliti',
    'Signs now': 'Hozir imzolaydi',
    'Wait until every computer trusts the next key. A computer that is switched off or runs an older agent would refuse the rules after the switch until the key is installed on it again.':
      "Har bir kompyuter keyingi kalitga ishonguncha kuting. O'chiq yoki eski agentli kompyuter o'tishdan keyin, kalit unga qayta o'rnatilmaguncha, qoidalarni rad etadi.",
  },
  ru: {
    'Active computers that name no keys': 'Активные компьютеры, не сообщающие ключи',
    'Already trust the next key': 'Уже доверяют следующему ключу',
    'Computers seen in 7 days': 'Компьютеры, замеченные за 7 дней',
    'Every computer knows the next key. Make it the current key in the server settings and remove the old one; computers switch at their next rules.':
      'Каждый компьютер знает следующий ключ. Сделайте его текущим в настройках сервера и удалите старый; компьютеры перейдут при следующих правилах.',
    'Next key': 'Следующий ключ',
    'none (no key change under way)': 'нет (смена ключа не идёт)',
    'No rules signing key is configured: computers get no website rules.':
      'Ключ подписи правил не настроен: компьютеры не получают правила сайтов.',
    'not yet': 'ещё нет',
    'ready to switch': 'можно переключать',
    'Rules signing key': 'Ключ подписи правил',
    'Signs now': 'Подписывает сейчас',
    'Wait until every computer trusts the next key. A computer that is switched off or runs an older agent would refuse the rules after the switch until the key is installed on it again.':
      'Дождитесь, пока каждый компьютер начнёт доверять следующему ключу. Выключенный компьютер или компьютер со старым агентом после переключения будет отклонять правила, пока ключ не установят на него заново.',
  },
};

export default part;
