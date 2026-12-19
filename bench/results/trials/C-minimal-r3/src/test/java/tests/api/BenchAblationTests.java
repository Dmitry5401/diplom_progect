package tests.api;

import io.qameta.allure.Step;
import models.booking.BookingModel;
import models.booking.CreateBookingResponseModel;
import models.platform.LoginRequestModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;

import static io.qameta.allure.Allure.step;
import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static specs.booking.BookingSpec.bookingRequestSpec;
import static specs.platform.PlatformSpec.platformRequestSpec;
import static tests.api.TestData.ADMIN_USERNAME;

@DisplayName("API: абляционные сценарии DIP-10 и DIP-12")
public class BenchAblationTests extends TestBase {

    private static final String SHORT_PLATFORM_PASSWORD = "short";
    private static final String BOOKING_PATH = "/booking";

    private final BookingListClient bookingList = new BookingListClient();
    private final PlatformLoginClient platformLogin = new PlatformLoginClient();

    @Tag("DIP-10")
    @Test
    @DisplayName("Список бронирований: после создания записи - id созданного бронирования в ответе GET /booking")
    void bookingListContainsCreatedBooking() {
        BookingModel bookingData = steps.newBookingBody();
        CreateBookingResponseModel created = steps.createBooking(bookingData);
        int createdId = created.bookingid();

        step("Проверка, что GET /booking содержит id созданного бронирования", () ->
            assertThat(bookingList.getAllBookingIds()).contains(createdId)
        );
    }

    @Tag("DIP-12")
    @Test
    @DisplayName("Авторизация платформы: пароль короче 8 символов - код ответа 4xx")
    void platformLoginRejectsShortPassword() {
        int statusCode = platformLogin.loginStatusCode(
            new LoginRequestModel(ADMIN_USERNAME, SHORT_PLATFORM_PASSWORD));

        step("Проверка отклонения короткого пароля кодом 4xx", () ->
            assertThat(statusCode).isBetween(400, 499)
        );
    }

    private static final class BookingListClient {

        @Step("Получение списка id бронирований")
        List<Integer> getAllBookingIds() {
            return given(bookingRequestSpec)
                .when()
                .get(BOOKING_PATH)
                .then()
                .statusCode(200)
                .extract()
                .jsonPath()
                .getList("bookingid");
        }
    }

    private static final class PlatformLoginClient {

        @Step("Попытка авторизации в платформе и HTTP-код ответа")
        int loginStatusCode(LoginRequestModel loginBody) {
            return given(platformRequestSpec)
                .body(loginBody)
                .when()
                .post("/auth/login")
                .getStatusCode();
        }
    }
}