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

@DisplayName("API bench: DIP-10 и DIP-12")
public class BenchAblationTests extends TestBase {

    private static final PlatformApiClient platform = new PlatformApiClient();
    private static final String SHORT_PASSWORD = "short7";

    @Tag("DIP-10")
    @Test
    @DisplayName("Список бронирований: после создания - id созданного бронирования в списке")
    void createdBookingAppearsInBookingList() {
        CreateBookingResponseModel created = steps.createBooking(steps.newBookingBody());
        int bookingId = created.bookingid();

        List<Integer> ids = api.booking.listBookingIds();

        step("Id созданного бронирования есть в ответе GET /booking", () ->
            assertThat(ids).contains(bookingId)
        );
    }

    @Tag("DIP-12")
    @Test
    @DisplayName("Логин платформы: пароль короче 8 символов - код ответа 4xx")
    void platformLoginRejectsShortPassword() {
        int status = platform.auth.loginStatusCode(
            new LoginRequestModel(ADMIN_USERNAME, SHORT_PASSWORD)
        );

        step("Сервер отвечает клиентской ошибкой 4xx", () ->
            assertThat(status).isBetween(400, 499)
        );
    }
}