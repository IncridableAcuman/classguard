import type { Part } from '../types';

/** Devices list compared with Guardo (map 5.17, D-273): columns, search, online count, several computers at once. */
const part: Part = {
  uz: {
    'Nothing was sent: {names}.': 'Hech narsa yuborilmadi: {names}.',
    '{action} sent to {count} computers; not sent to {names}.':
      '{action} {count} ta kompyuterga yuborildi; {names} ga yuborilmadi.',
    'Select all active computers on this page': "Shu sahifadagi barcha faol kompyuterlarni belgilash",
    'Select {name}': '{name} ni belgilash',
    '{total} computers, {online} online now': '{total} ta kompyuter, hozir {online} tasi onlayn',
    'in the chosen branch or room': 'tanlangan filial yoki xonada',
    'Name, signed-in account or IP address': 'Nomi, kirgan foydalanuvchi yoki IP manzil',
    'Actions for the selected computers': 'Belgilangan kompyuterlar uchun amallar',
    '{count} selected': '{count} ta belgilangan',
    '{count} selected computers': '{count} ta belgilangan kompyuter',
    Network: 'Tarmoq',
    'no IPv4 address': "IPv4 manzil yo'q",
  },
  ru: {
    'Nothing was sent: {names}.': 'Ничего не отправлено: {names}.',
    '{action} sent to {count} computers; not sent to {names}.': [
      '{action}: отправлено на {count} компьютер; не отправлено: {names}.',
      '{action}: отправлено на {count} компьютера; не отправлено: {names}.',
      '{action}: отправлено на {count} компьютеров; не отправлено: {names}.',
    ],
    'Select all active computers on this page': 'Выбрать все активные компьютеры на этой странице',
    'Select {name}': 'Выбрать {name}',
    '{total} computers, {online} online now': 'Компьютеров: {total}, сейчас в сети: {online}',
    'in the chosen branch or room': 'в выбранном филиале или кабинете',
    'Name, signed-in account or IP address': 'Имя, вошедший пользователь или IP-адрес',
    'Actions for the selected computers': 'Действия для выбранных компьютеров',
    '{count} selected': ['Выбран {count}', 'Выбрано {count}', 'Выбрано {count}'],
    '{count} selected computers': [
      '{count} выбранный компьютер',
      '{count} выбранных компьютера',
      '{count} выбранных компьютеров',
    ],
    Network: 'Сеть',
    'no IPv4 address': 'нет IPv4-адреса',
  },
};

export default part;
