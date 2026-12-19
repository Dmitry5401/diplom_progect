package tests.api;

import api.platform.PlatformAuthApi;
import models.booking.CreateBookingResponseModel;
import models.platform.LoginRequestModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static io.qameta.allure.Allure.step;
import static org.assertj.core.api.Assertions.assertThat;
import static tests.api.TestData.ADMIN_USERNAME;

@DisplayName("API bench: DIP-10 и DIP-12")
public class BenchAblationTests extends TestBase {

    private static final String SHORT_PASSWORD = "abc1234";
    private final PlatformAuthApi platformAuth = new PlatformAuthApi();

    @Tag("DIP-10")
    @Test
    @DisplayName("GET /booking: после создания бронирования - id присутствует в списке")
    void getBookingListContainsCreatedBooking() {
        CreateBookingResponseModel created = steps.createBooking(steps.newBookingBody());
        int bookingId = created.bookingid();

        var bookingIds = api.booking.listBookingIds();

        step("Созданное бронирование есть в списке GET /booking", () ->
            assertThat(bookingIds).contains(bookingId)
        );
    }

    @Tag("DIP-12")
    @Test
    @DisplayName("POST /api/auth/login: пароль короче 8 символов - ответ 4xx")
    void platformLoginRejectsShortPassword() {
        int status = platformAuth.loginStatusCode(new LoginRequestModel(ADMIN_USERNAME, SHORT_PASSWORD));

        step("Короткий пароль не принят платформой (ожидается 4xx)", () ->
            assertThat(status).isBetween(400, 499)
        );
    }
}