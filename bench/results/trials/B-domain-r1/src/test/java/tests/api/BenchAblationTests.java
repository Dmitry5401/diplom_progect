package tests.api;

import api.platform.PlatformApiClient;
import models.booking.CreateBookingResponseModel;
import models.platform.LoginRequestModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;

import static io.qameta.allure.Allure.step;
import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("API bench: правила DIP-10 и DIP-12")
public class BenchAblationTests extends TestBase {

    private static final String SHORT_PASSWORD = "short1";
    private static final PlatformApiClient platformApi = new PlatformApiClient();

    @Test
    @Tag("DIP-10")
    @DisplayName("GET /booking: после создания бронирования - созданный id в списке")
    void listBookingsContainsCreatedBooking() {
        CreateBookingResponseModel created = steps.createBooking(steps.newBookingBody());
        int bookingId = created.bookingid();

        List<Integer> ids = api.booking.listBookingIds();

        step("Проверка, что id созданного бронирования есть в списке", () ->
            assertThat(ids).contains(bookingId)
        );
    }

    @Test
    @Tag("DIP-12")
    @DisplayName("POST /api/auth/login: пароль короче 8 символов - ответ 4xx")
    void platformLoginRejectsShortPassword() {
        int status = platformApi.auth.loginStatusCode(
            new LoginRequestModel(TestData.ADMIN_USERNAME, SHORT_PASSWORD)
        );

        step("Проверка, что короткий пароль отклонён с кодом 4xx", () ->
            assertThat(status).isBetween(400, 499)
        );
    }
}