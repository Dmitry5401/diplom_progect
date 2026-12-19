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
import static tests.api.TestData.ADMIN_USERNAME;

@DisplayName("API ablation: DIP-10 и DIP-12")
public class BenchAblationTests extends TestBase {

    private static final PlatformApiClient platformApi = new PlatformApiClient();
    private static final String SHORT_PASSWORD = "short7";

    @Test
    @Tag("DIP-10")
    @DisplayName("GET /booking: после создания бронирования - id в списке")
    void getBookingListContainsCreatedBooking() {
        CreateBookingResponseModel created = steps.createBooking(steps.newBookingBody());
        int bookingId = created.bookingid();

        List<Integer> bookingIds = api.booking.getBookingIds();

        step("Проверка наличия созданного бронирования в списке", () ->
            assertThat(bookingIds).contains(bookingId)
        );
    }

    @Test
    @Tag("DIP-12")
    @DisplayName("POST /api/auth/login: пароль короче 8 символов - ответ 4xx")
    void platformLoginRejectsShortPassword() {
        int statusCode = platformApi.auth.loginStatusCode(
            new LoginRequestModel(ADMIN_USERNAME, SHORT_PASSWORD)
        );

        step("Проверка отклонения короткого пароля", () ->
            assertThat(statusCode).isBetween(400, 499)
        );
    }
}