package com.caffeine.nabiz.config;

import com.caffeine.nabiz.model.entity.AppUser;
import com.caffeine.nabiz.model.entity.Product;
import com.caffeine.nabiz.model.Role;
import com.caffeine.nabiz.repository.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.ApplicationArguments;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DataInitializerTest {

    @Mock private UserRepository userRepository;
    @Mock private ProductRepository productRepository;
    @Mock private CampaignRepository campaignRepository;
    @Mock private StockRepository stockRepository;
    @Mock private BasketRepository basketRepository;
    @Mock private OrderRepository orderRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private ApplicationArguments applicationArguments;

    @Test
    void emptyCatalogCreatesFiftyDistinctProductsEvenWhenUsersExist() {
        when(userRepository.findByUsername("user")).thenReturn(Optional.empty());
        when(productRepository.count()).thenReturn(0L);

        initializer().run(applicationArguments);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Product>> productsCaptor = ArgumentCaptor.forClass(List.class);
        verify(productRepository).saveAll(productsCaptor.capture());

        List<Product> products = productsCaptor.getValue();
        assertThat(products).hasSize(50);
        assertThat(products).extracting(Product::getCode).doesNotHaveDuplicates();
        assertThat(products).extracting(Product::getName).doesNotHaveDuplicates();
        assertThat(products).allSatisfy(product -> assertThat(product.getCategory()).isNotNull());
    }

    @Test
    void populatedCatalogIsNotSeededAgain() {
        when(userRepository.findByUsername("user")).thenReturn(Optional.empty());
        when(productRepository.count()).thenReturn(50L);

        initializer().run(applicationArguments);

        verify(productRepository, never()).saveAll(any());
    }

    @Test
    void demoUserContainsProfileAndAuthenticationDataInOneEntity() {
        when(userRepository.findByUsername("user")).thenReturn(Optional.empty());
        when(userRepository.findByUsername("admin")).thenReturn(Optional.of(new AppUser()));
        when(productRepository.count()).thenReturn(1L);

        initializer().run(applicationArguments);

        ArgumentCaptor<AppUser> userCaptor = ArgumentCaptor.forClass(AppUser.class);
        verify(userRepository).save(userCaptor.capture());
        AppUser user = userCaptor.getValue();
        assertThat(user.getUsername()).isEqualTo("user");
        assertThat(user.getName()).isEqualTo("Demo Kullanici");
        assertThat(user.getEmail()).isEqualTo("user@nabiz.local");
        assertThat(user.getRole()).isEqualTo(Role.ROLE_USER);
        assertThat(user.isEnabled()).isTrue();
    }

    private DataInitializer initializer() {
        return new DataInitializer(
                userRepository,
                productRepository,
                campaignRepository,
                stockRepository,
                basketRepository,
                orderRepository,
                passwordEncoder);
    }
}
