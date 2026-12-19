package tests.api;

import api.platform.PlatformApiClient;
import models.booking.BookingModel;
import models.booking.CreateBookingResponseModel;
import models.platform.LoginRequestModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static io.qameta.allure.Allure.step;
import static org.assertj.core.api.Assertions.assertThat;
import static tests.api.TestData.ADMIN_USERNAME;

@DisplayName("API bench: правила DIP-10 и DIP-12")
public class BenchAblationTests extends TestBase {

    private static final PlatformApiClient platformApi = new PlatformApiClient();

    private static final String SHORT_PASSWORD = "short7";

    @Test
    @Tag("DIP-10")
    @DisplayName("GET /booking: после создания бронирования - id присутствует в списке")
    void createdBookingAppearsInListTest() {
        BookingModel bookingData = steps.newBookingBody();
        CreateBookingResponseModel created = steps.createBooking(bookingData);

        step("Проверка наличия созданного id в списке GET /booking", () -> {
            assertThat(api.booking.listBookingIds()).contains(created.bookingid());
        });
    }

    @Test
    @Tag("DIP-12")
    @DisplayName("POST /api/auth/login: пароль короче 8 символов - ответ 4xx")
    void platformLoginRejectsShortPasswordTest() {
        int status = platformApi.auth.loginStatusCode(
            new LoginRequestModel(ADMIN_USERNAME, SHORT_PASSWORD));

        step("Проверка отклонения короткого пароля", () ->
            assertThat(status).isBetween(400, 499)
        );
    }
}