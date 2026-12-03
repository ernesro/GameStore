package com.gameStore.ernestasUrbonas.mapper;

import com.gameStore.ernestasUrbonas.dto.OrderResponseDTO;
import com.gameStore.ernestasUrbonas.model.Order;
import com.gameStore.ernestasUrbonas.model.OrderItem;
import com.gameStore.ernestasUrbonas.model.Product;
import com.gameStore.ernestasUrbonas.model.UserEntity;
import com.gameStore.ernestasUrbonas.model.enums.OrderStatus;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class OrderMapperTest {

    private final OrderMapper orderMapper = new OrderMapper();

    @Test
    void toResponseDTO_shouldUseStoredItemPriceInsteadOfCurrentProductPrice() {
        // ARRANGE
        UserEntity user = new UserEntity();
        user.setId(1L);

        Product product = new Product();
        product.setId(10L);
        product.setPrice(99.99);

        OrderItem item = new OrderItem();
        item.setId(100L);
        item.setProduct(product);
        item.setQuantity(2);
        item.setPrice(49.99);

        Order order = new Order();
        order.setId(1L);
        order.setUser(user);
        order.setStatus(OrderStatus.PENDING);
        order.setCreatedAt(LocalDateTime.now());
        order.setPrice(99.98);
        order.setItems(List.of(item));

        // ACT
        OrderResponseDTO response = orderMapper.toResponseDTO(order);

        // ASSERT
        assertThat(response.getItems()).hasSize(1);
        assertThat(response.getItems().get(0).getPrice()).isEqualTo(49.99);
        assertThat(response.getItems().get(0).getProductId()).isEqualTo(10L);
    }
}
