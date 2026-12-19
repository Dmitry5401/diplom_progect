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

@DisplayName("API bench: правила DIP-10 и DIP-12")
public class BenchAblationTests extends TestBase {

    private static final PlatformApiClient platformApi = new PlatformApiClient();

    @Tag("DIP-10")
    @Test
    @DisplayName("Список бронирований: после создания - id присутствует в GET /booking")
    void bookingListContainsCreatedBooking() {
        CreateBookingResponseModel created = steps.createBooking(steps.newBookingBody());
        int bookingId = created.bookingid();

        List<Integer> bookingIds = api.booking.listBookingIds();

        step("Id созданного бронирования есть в списке", () ->
            assertThat(bookingIds).contains(bookingId)
        );
    }

    @Tag("DIP-12")
    @Test
    @DisplayName("Логин платформы: пароль из 7 символов - HTTP 4xx")
    void platformRejectsShortPassword() {
        int status = platformApi.auth.loginStatusCode(
            new LoginRequestModel(ADMIN_USERNAME, "1234567"));

        step("Отказ при коротком пароле", () ->
            assertThat(status).isBetween(400, 499)
        );
    }
}