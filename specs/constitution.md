# Конституция проекта diplom_progect

Принципы для любой задачи с автотестами в этом репозитории.

1. **Слои.** Тест описывает сценарий; HTTP — в `api/*ApiClient`, локаторы — в `pages/`, шаги Allure — на методах клиентов и в `step(...)`.
2. **Два стенда.** Restful Booker (`restful-booker.herokuapp.com`) для API CRUD; платформа `automationintesting.online` для UI. Пароли задаются через `-DadminPassword`, API и UI не смешивать в одной команде Gradle без учёта этого.
3. **Свои данные.** Бронирования и комнаты создаются в тесте и удаляются в `@AfterEach` / `TestBase.cleanUpCreatedBookings`.
4. **Ожидание из требования.** Код ответа и тело сверяются с OpenAPI, README и `specs/requirements.md`, а не подгоняются под фактический ответ при расхождении.
5. **Отчёт.** API-запросы попадают в Allure через listener и `@Step`; UI — через `helpers.Attach` при падении.