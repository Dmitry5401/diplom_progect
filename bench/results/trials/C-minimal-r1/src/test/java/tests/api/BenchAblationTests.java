package tests.api;

import api.platform.PlatformApiClient;
import models.platform.LoginRequestModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static io.qameta.allure.Allure.step;
import static org.assertj.core.api.Assertions.assertThat;
import static tests.api.TestData.ADMIN_USERNAME;

@DisplayName("API bench: DIP-10 и DIP-12")
public class BenchAblationTests extends TestBase {

    private static final PlatformApiClient platformApi = new PlatformApiClient();
    private static final String SHORT_PASSWORD = "short1";

    @Tag("DIP-10")
    @Test
    @DisplayName("Бронирование: после POST /booking - id в списке GET /booking")
    void createdBookingAppearsInList() {
        var created = steps.createBooking(steps.newBookingBody());
        int bookingId = created.bookingid();

        var bookingIds = api.booking.listBookingIds();

        step("Созданное бронирование присутствует в списке", () ->
            assertThat(bookingIds).contains(bookingId)
        );
    }

    @Tag("DIP-12")
    @Test
    @DisplayName("Админка платформы: пароль короче 8 символов - ответ 4xx")
    void platformLoginRejectsShortPassword() {
        int status = platformApi.auth.loginStatusCode(
            new LoginRequestModel(ADMIN_USERNAME, SHORT_PASSWORD)
        );

        step("Короткий пароль отклонён", () ->
            assertThat(status).isBetween(400, 499)
        );
    }
}