package com.designgen.application.tools;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.StringReader;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.designgen.application.service.ProductEmbeddingService;
import com.designgen.application.service.ProductImageService;
import com.designgen.domain.model.Product;
import com.designgen.domain.repository.ProductRepository;

@ExtendWith(MockitoExtension.class)
@DisplayName("ProductService CSV import unit tests")
class ProductServiceTest {

    @Mock
    private ProductRepository productRepository;

    @Mock
    private ProductImageService productImageService;

    @Mock
    private ProductEmbeddingService productEmbeddingService;

    @InjectMocks
    private ProductService productService;

    @Test
    @DisplayName("imports new products and reports them as created")
    void importFromCsvCreatesNewProducts() throws Exception {
        when(productRepository.findByProductId(any())).thenReturn(Optional.empty());
        when(productRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        String csv = """
                productId,name,category,style,color,material,price,imageUrl,purchaseUrl,inStock
                sofa-001,Диван Осло,sofa,scandinavian,grey,fabric,45000,https://img/sofa.jpg,https://shop/sofa,true
                chair-002,Кресло Тренд,chair,loft,black,leather,12000,,,
                """;

        ProductImportResult result = productService.importFromCsv(new StringReader(csv));

        assertThat(result.created()).isEqualTo(2);
        assertThat(result.updated()).isZero();
        assertThat(result.errors()).isEmpty();

        ArgumentCaptor<Product> captor = ArgumentCaptor.forClass(Product.class);
        verify(productRepository, times(2)).save(captor.capture());

        Product sofa = captor.getAllValues().get(0);
        assertThat(sofa.getProductId()).isEqualTo("sofa-001");
        assertThat(sofa.getPrice()).isEqualByComparingTo(new BigDecimal("45000"));
        assertThat(sofa.getInStock()).isTrue();

        Product chair = captor.getAllValues().get(1);
        assertThat(chair.getPrice()).isEqualByComparingTo(new BigDecimal("12000"));
        assertThat(chair.getImageUrl()).isNull();
        assertThat(chair.getInStock()).isTrue();
    }

    @Test
    @DisplayName("rejects a row with a missing/blank price instead of silently importing it as free")
    void importFromCsvRejectsMissingPrice() throws Exception {
        when(productRepository.findByProductId(any())).thenReturn(Optional.empty());

        String csv = """
                productId,name,category,style,price
                chair-002,Кресло Тренд,chair,loft,
                """;

        ProductImportResult result = productService.importFromCsv(new StringReader(csv));

        assertThat(result.created()).isZero();
        assertThat(result.errors()).hasSize(1);
        assertThat(result.errors().get(0)).contains("price");
        verify(productRepository, never()).save(any());
    }

    @Test
    @DisplayName("updates an existing product matched by productId instead of creating a duplicate")
    void importFromCsvUpdatesExistingProduct() throws Exception {
        Product existing = Product.builder()
                .id(1L)
                .productId("sofa-001")
                .name("Old name")
                .category("sofa")
                .style("scandinavian")
                .price(BigDecimal.TEN)
                .inStock(true)
                .build();
        when(productRepository.findByProductId("sofa-001")).thenReturn(Optional.of(existing));
        when(productRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        String csv = """
                productId,name,category,style,price,inStock
                sofa-001,New name,sofa,scandinavian,50000,false
                """;

        ProductImportResult result = productService.importFromCsv(new StringReader(csv));

        assertThat(result.created()).isZero();
        assertThat(result.updated()).isEqualTo(1);

        ArgumentCaptor<Product> captor = ArgumentCaptor.forClass(Product.class);
        verify(productRepository).save(captor.capture());
        assertThat(captor.getValue().getName()).isEqualTo("New name");
        assertThat(captor.getValue().getPrice()).isEqualByComparingTo(new BigDecimal("50000"));
        assertThat(captor.getValue().getInStock()).isFalse();
    }

    @Test
    @DisplayName("collects a per-row error without aborting the rest of the import")
    void importFromCsvCollectsRowErrorsWithoutAborting() throws Exception {
        when(productRepository.findByProductId(any())).thenReturn(Optional.empty());
        when(productRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        String csv = """
                productId,name,category,style,price
                ,Missing id,sofa,scandinavian,10000
                sofa-002,Valid row,sofa,scandinavian,10000
                """;

        ProductImportResult result = productService.importFromCsv(new StringReader(csv));

        assertThat(result.created()).isEqualTo(1);
        assertThat(result.errors()).hasSize(1);
        assertThat(result.errors().get(0)).contains("productId");
        verify(productRepository, times(1)).save(any());
    }

    @Test
    @DisplayName("rejects a row with an unparseable price")
    void importFromCsvRejectsInvalidPrice() throws Exception {
        when(productRepository.findByProductId(any())).thenReturn(Optional.empty());

        String csv = """
                productId,name,category,style,price
                sofa-001,Диван,sofa,scandinavian,not-a-number
                """;

        ProductImportResult result = productService.importFromCsv(new StringReader(csv));

        assertThat(result.created()).isZero();
        assertThat(result.errors()).hasSize(1);
        verify(productRepository, never()).save(any());
    }

    @Test
    @DisplayName("delegates imageUrl through ProductImageService and stores its result")
    void importFromCsvMirrorsImageUrlThroughProductImageService() throws Exception {
        when(productRepository.findByProductId(any())).thenReturn(Optional.empty());
        when(productRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(productImageService.mirrorImage("sofa-001", "https://img/sofa.jpg"))
                .thenReturn("products/sofa-001.jpg");

        String csv = """
                productId,name,category,style,price,imageUrl
                sofa-001,Диван Осло,sofa,scandinavian,45000,https://img/sofa.jpg
                """;

        productService.importFromCsv(new StringReader(csv));

        ArgumentCaptor<Product> captor = ArgumentCaptor.forClass(Product.class);
        verify(productRepository).save(captor.capture());
        assertThat(captor.getValue().getImageUrl()).isEqualTo("products/sofa-001.jpg");
    }

    @Test
    @DisplayName("backfillImages migrates only products with an external imageUrl")
    void backfillImagesMigratesOnlyExternalUrls() {
        Product external = Product.builder().productId("sofa-001").imageUrl("https://img/sofa.jpg").build();
        Product internal = Product.builder().productId("chair-002").imageUrl("products/chair-002.jpg").build();
        Product noImage = Product.builder().productId("lamp-003").imageUrl(null).build();
        when(productRepository.findAll()).thenReturn(List.of(external, internal, noImage));
        when(productImageService.mirrorImage("sofa-001", "https://img/sofa.jpg"))
                .thenReturn("products/sofa-001.jpg");

        ProductImageBackfillResult result = productService.backfillImages();

        assertThat(result.migrated()).isEqualTo(1);
        assertThat(result.failed()).isZero();
        assertThat(external.getImageUrl()).isEqualTo("products/sofa-001.jpg");
        verify(productRepository).save(external);
        verify(productRepository, never()).save(internal);
        verify(productRepository, never()).save(noImage);
        verify(productImageService, never()).mirrorImage(eq("chair-002"), any());
        verify(productImageService, never()).mirrorImage(eq("lamp-003"), any());
    }

    @Test
    @DisplayName("backfillImages counts a still-external result as failed without saving")
    void backfillImagesCountsMirrorFailureWithoutSaving() {
        Product external = Product.builder().productId("sofa-001").imageUrl("https://img/sofa.jpg").build();
        when(productRepository.findAll()).thenReturn(List.of(external));
        when(productImageService.mirrorImage("sofa-001", "https://img/sofa.jpg"))
                .thenReturn("https://img/sofa.jpg");

        ProductImageBackfillResult result = productService.backfillImages();

        assertThat(result.migrated()).isZero();
        assertThat(result.failed()).isEqualTo(1);
        verify(productRepository, never()).save(any());
    }
}
