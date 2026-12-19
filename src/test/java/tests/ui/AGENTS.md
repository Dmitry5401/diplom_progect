# tests/ui/AGENTS.md

Дополнения к `../AGENTS.md` для UI на Selenide.

- Действия и локаторы — в `pages/` (например `ReservationPage`), не в тесте.
- Данные комнаты и даты заезда готовь через API платформы (`PlatformRoomApi`, `testdata`), затем проверяй браузер.
- Вложения при падении — через `helpers.Attach` в `BaseTest`.
- Локаторы: приоритет `data-testid`, роли, текст; XPath в тестах и Page Object ловит **J014**.