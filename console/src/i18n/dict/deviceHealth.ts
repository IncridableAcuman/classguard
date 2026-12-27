import type { Part } from '../types';

/** Disk and battery health on the device page and in alerts (map 10.9, D-271). */
const part: Part = {
  uz: {
    'A disk reports a problem (SMART)': 'Disk muammo haqida xabar bermoqda (SMART)',
    'Battery below half of its design capacity': "Batareya loyihaviy sig'imining yarmidan past",
    'Hardware': 'Uskuna',
    'Healthy': 'Soz',
    'Disks and battery': 'Disklar va batareya',
    '{value} °C': '{value} °C',
    '{value} % of rated life used': 'resursining {value} % i ishlatilgan',
    '{value} hours powered on': '{value} soat ishlagan',
    'Battery': 'Batareya',
    '{value} % charged': '{value} % zaryadlangan',
    'on mains power': 'tarmoqdan quvvat olmoqda',
    'on battery': 'batareyada ishlamoqda',
    'holds {value} % of its design capacity': "loyihaviy sig'imining {value} % ini saqlaydi",
    '{value} charge cycles': '{value} ta zaryad sikli',
    'The computer reported no disk or battery details.': "Kompyuter disk yoki batareya haqida ma'lumot bermadi.",
    'Read {time}': "O'qilgan vaqt: {time}",
  },
  ru: {
    'A disk reports a problem (SMART)': 'Диск сообщает о проблеме (SMART)',
    'Battery below half of its design capacity': 'Батарея ниже половины проектной ёмкости',
    'Hardware': 'Оборудование',
    'Healthy': 'Исправен',
    'Disks and battery': 'Диски и батарея',
    '{value} °C': '{value} °C',
    '{value} % of rated life used': 'израсходовано {value} % ресурса',
    '{value} hours powered on': 'наработка {value} ч',
    'Battery': 'Батарея',
    '{value} % charged': 'заряд {value} %',
    'on mains power': 'питание от сети',
    'on battery': 'работает от батареи',
    'holds {value} % of its design capacity': 'держит {value} % проектной ёмкости',
    '{value} charge cycles': 'циклов заряда: {value}',
    'The computer reported no disk or battery details.': 'Компьютер не сообщил сведений о дисках и батарее.',
    'Read {time}': 'Считано {time}',
  },
};

export default part;
