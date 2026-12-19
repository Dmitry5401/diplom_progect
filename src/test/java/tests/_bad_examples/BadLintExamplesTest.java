package tests._bad_examples;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Примеры нарушений для самопроверки линтера. В обычный прогон Gradle не входят.
 */
@DisplayName("Плохие примеры для tools/lint_tests.py")
class BadLintExamplesTest {

    // expect: J010
    @Tag("DIP-6")
    @Test
    @DisplayName("Бронирование: несуществующий id - ответ 404")
    void testDirectGivenInTest() {
        int status = given()
            .baseUri("https://restful-booker.herokuapp.com")
            .when()
            .get("/booking/999999999")
            .getStatusCode();
        assertThat(status).isEqualTo(404);
    }
}