# Формы тестов (образцы)

## API (Booker)

```java
@Tag("DIP-5")
@Test
@DisplayName("Бронирование: существующий id - данные совпадают с созданными")
void getBookingById() { /* steps + assertThat */ }
```

## UI (платформа)

```java
@Feature("UI: …")
@DisplayName("UI …")
class RoomUiTests extends BaseTest {
    @Tag("DIP-11")
    @Test
    @DisplayName("Комната: создана через API - отображается на странице бронирования")
    void createdRoomIsDisplayed() { /* step API, open page, check */ }
}
```