package com.designgen.infrastructure.mail;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

@DisplayName("Prices in the design-ready email are approximate, like in the app")
class EmailTemplateRendererPricesTest {

    private static final String NBSP = " ";

    private EmailTemplateRenderer renderer;

    @BeforeEach
    void setUp() {
        renderer = new EmailTemplateRenderer();
        ReflectionTestUtils.setField(renderer, "appBaseUrl", "https://api.test");
    }

    @Test
    @DisplayName("rounded down to 10 below 1000 and to 100 above, prefixed 'от' - the app's formatPrice rule")
    void approxPriceFollowsTheAppRule() {
        assertThat(EmailTemplateRenderer.approxPrice(new BigDecimal("999"))).isEqualTo("от 990" + NBSP + "₽");
        assertThat(EmailTemplateRenderer.approxPrice(new BigDecimal("1000"))).isEqualTo("от 1" + NBSP + "000" + NBSP + "₽");
        assertThat(EmailTemplateRenderer.approxPrice(new BigDecimal("14199.99"))).isEqualTo("от 14" + NBSP + "100" + NBSP + "₽");
        assertThat(EmailTemplateRenderer.approxPrice(new BigDecimal("36789"))).isEqualTo("от 36" + NBSP + "700" + NBSP + "₽");
        assertThat(EmailTemplateRenderer.approxPrice(new BigDecimal("1234567"))).isEqualTo("от 1" + NBSP + "234" + NBSP + "500" + NBSP + "₽");
    }

    @Test
    @DisplayName("product prices and the total in both the HTML and the text part are approximate, never exact")
    void emailShowsOnlyApproximatePrices() {
        DesignCompletedEmailData data = DesignCompletedEmailData.builder()
                .presetName("Сканди").resolution("1K").mode("Индивидуальный")
                .resultUrl("https://site.test/open/task/t1")
                .products(List.of(ProductListItem.builder()
                        .name("Диван").price(new BigDecimal("14199")).purchaseUrl("https://shop.test/p").build()))
                .totalCost(new BigDecimal("14199"))
                .build();

        EmailTemplateRenderer.RenderedEmail email = renderer.designCompleted(data);

        assertThat(email.html()).contains("от 14" + NBSP + "100" + NBSP + "₽").doesNotContain("14199");
        assertThat(email.text()).contains("от 14" + NBSP + "100" + NBSP + "₽").doesNotContain("14199");
        assertThat(email.html()).contains("Купить в маркетплейсе").doesNotContain("партн");
        assertThat(email.text()).doesNotContain("партн");
    }
}
