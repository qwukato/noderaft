figma.showUI(__html__, { width: 300, height: 380, themeColors: true })

const pick = list => list[Math.floor(Math.random() * list.length)]
const number = (from, to) => from + Math.floor(Math.random() * (to - from + 1))
const first = [{{'Anna', 'Max', 'Sofia', 'Leo', 'Mia', 'Daniel', 'Emma', 'Artem', 'Nora', 'Felix'|'Анна', 'Максим', 'София', 'Лев', 'Мария', 'Даниил', 'Ева', 'Артём', 'Вера', 'Тимур'}}]
const last = [{{'Miller', 'Stone', 'Parker', 'Reed', 'Hayes', 'Brooks', 'Cole', 'Lane'|'Ким', 'Шевченко', 'Белых', 'Левченко', 'Гончар', 'Дурново', 'Седых', 'Мельник'}}]
const cities = [{{'Berlin', 'Lisbon', 'Tokyo', 'Oslo', 'Toronto', 'Seoul', 'Prague'|'Москва', 'Казань', 'Минск', 'Алматы', 'Тбилиси', 'Самара', 'Пермь'}}]
const phrases = [{{'See you tomorrow!', 'Looks great', 'On my way', 'Let’s try it', 'Thank you!', 'Call me later'|'До завтра!', 'Выглядит отлично', 'Уже еду', 'Давай попробуем', 'Спасибо!', 'Перезвони позже'}}]

const kinds = {
  name: () => `${pick(first)} ${pick(last)}`,
  city: () => pick(cities),
  price: () => `${number(1, 99) * 10} {{€|₽}}`,
  phone: () => `+${number(1, 9)} ${number(100, 999)} ${number(100, 999)}-${number(10, 99)}-${number(10, 99)}`,
  email: () => `${pick(['anna', 'max', 'leo', 'mia', 'nora'])}${number(1, 99)}@mail.com`,
  date: () => new Date(Date.now() - number(0, 300) * 864e5).toISOString().slice(0, 10).split('-').reverse().join('.'),
  time: () => `${number(0, 23)}:${String(number(0, 59)).padStart(2, '0')}`,
  message: () => pick(phrases),
}

function texts(nodes) {
  const all = []
  for (const n of nodes) { if (n.type === 'TEXT') all.push(n); else if ('findAllWithCriteria' in n) all.push(...n.findAllWithCriteria({ types: ['TEXT'] })) }
  return all
}

figma.ui.onmessage = async kind => {
  const list = texts(figma.currentPage.selection)
  if (!list.length) { figma.notify('{{Select texts, or what holds them|Выделите тексты или то, в чём они лежат}}'); return }
  for (const t of list) {
    await Promise.all(t.getRangeAllFontNames(0, t.characters.length).map(figma.loadFontAsync))
    t.characters = kinds[kind]()
  }
  figma.notify(`{{Texts filled|Заполнено текстов}}: ${list.length}`)
}
