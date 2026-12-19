package api.platform;

import io.qameta.allure.Step;
import models.platform.LoginRequestModel;

import static io.restassured.RestAssured.given;
import static specs.platform.PlatformSpec.platformRequestSpec;

public class PlatformAuthApi {

    @Step("Авторизация в админке: код ответа без проверки успеха")
    public int loginStatusCode(LoginRequestModel loginBody) {
        return given(platformRequestSpec)
            .body(loginBody)
            .when()
            .post("/auth/login")
            .getStatusCode();
    }

    @Step("Авторизация в админке и получение токена")
    public String login(LoginRequestModel loginBody) {
        return given(platformRequestSpec)
            .body(loginBody)
            .when()
            .post("/auth/login")
            .then()
            .statusCode(200)
            .extract()
            .cookie("token");
    }
}
