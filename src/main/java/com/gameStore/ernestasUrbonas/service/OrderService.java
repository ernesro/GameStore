package com.gameStore.ernestasUrbonas.service;

import com.gameStore.ernestasUrbonas.dto.OrderRequestDTO;
import com.gameStore.ernestasUrbonas.dto.OrderResponseDTO;
import com.gameStore.ernestasUrbonas.dto.OrderUpdateDTO;
import com.gameStore.ernestasUrbonas.dto.StockDTO;
import com.gameStore.ernestasUrbonas.exception.ForbiddenException;
import com.gameStore.ernestasUrbonas.exception.InvalidOrderStatusTransitionException;
import com.gameStore.ernestasUrbonas.exception.NegativeStockException;
import com.gameStore.ernestasUrbonas.exception.NotFoundException;
import com.gameStore.ernestasUrbonas.kafka.event.LowStockEvent;
import com.gameStore.ernestasUrbonas.kafka.event.OrderCreatedEvent;
import com.gameStore.ernestasUrbonas.kafka.event.OrderStatusChangedEvent;
import com.gameStore.ernestasUrbonas.kafka.producer.KafkaProducerService;
import com.gameStore.ernestasUrbonas.mapper.OrderMapper;
import com.gameStore.ernestasUrbonas.model.Order;
import com.gameStore.ernestasUrbonas.model.OrderItem;
import com.gameStore.ernestasUrbonas.model.Product;
import com.gameStore.ernestasUrbonas.model.UserEntity;
import com.gameStore.ernestasUrbonas.model.enums.OrderStatus;
import com.gameStore.ernestasUrbonas.repository.OrderItemRepository;
import com.gameStore.ernestasUrbonas.repository.OrderRepository;
import com.gameStore.ernestasUrbonas.repository.ProductRepository;
import com.gameStore.ernestasUrbonas.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
public class OrderService {
    private final StockService stockService;
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final UserRepository userRepository;
    private final ProductRepository productRepository;
    private final OrderMapper orderMapper;
    private KafkaProducerService kafkaProducerService;

    @Autowired
    public OrderService(StockService stockService, OrderRepository orderRepository,
                        OrderItemRepository orderItemRepository, UserRepository userRepository,
                        ProductRepository productRepository, OrderMapper orderMapper) {
        this.stockService = stockService;
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
        this.userRepository = userRepository;
        this.productRepository = productRepository;
        this.orderMapper = orderMapper;
    }

    @Autowired(required = false)
    public void setKafkaProducerService(KafkaProducerService kafkaProducerService) {
        this.kafkaProducerService = kafkaProducerService;
    }

    /**
     * Create a new order.
     *
     * @param dto Data Transfer Object containing order details.
     * @return The created OrderDTO.
     */
    @Transactional
    public OrderResponseDTO createOrder(OrderRequestDTO dto, String username) {
        UserEntity user = getCurrentUser(username);

        Order order = orderMapper.toEntity(dto);
        order.setUser(user);

        double total = 0;
        for (int i = 0; i < dto.getItems().size(); i++) {
            Product product = productRepository.findById(dto.getItems().get(i).getProductId())
                    .orElseThrow(() -> new NotFoundException("Product not found"));

            OrderItem item = order.getItems().get(i);

            StockDTO itemStock = stockService.findStockByWarehouseAndProduct(dto.getWarehouseId(), product.getId());
            int newStock = itemStock.getQuantity() - item.getQuantity();

            if (newStock < 0)
                throw new NegativeStockException
                        ("Cannot create the order. Actual Stock for " + product.getName()
                                + " is " + itemStock.getQuantity() + " and the order needs " + item.getQuantity());

            if (newStock <= 5)
                if (kafkaProducerService != null) {
                    kafkaProducerService.sendLowStockEvent(
                            new LowStockEvent(product.getId(), dto.getWarehouseId(), itemStock.getId(), newStock)
                    );
                }

            stockService.updateStockQuantity(product.getId(), dto.getWarehouseId(), newStock);

            item.setProduct(product);
            item.setOrder(order);
            item.setPrice(product.getPrice());

            total += item.getPrice() * item.getQuantity();
        }

        order.setPrice(total);
        Order savedOrder = orderRepository.save(order);
        if (kafkaProducerService != null) {
            kafkaProducerService.sendOrderCreatedEvent(
                    new OrderCreatedEvent(savedOrder.getId(), savedOrder.getUser().getId(), savedOrder.getPrice())
            );
        }
        return orderMapper.toResponseDTO(savedOrder);
    }

    /**
     * Find all orders for a user.
     *
     * <p>Regular users can only access their own orders. Admins may query any user.</p>
     *
     * @param userId  Requested user ID. When null, the authenticated user's orders are returned.
     * @param username Authenticated username extracted from the JWT.
     * @param isAdmin  Whether the authenticated user has the ADMIN role.
     * @return The list of Orders as OrderResponseDTO.
     */
    @Transactional(readOnly = true)
    public List<OrderResponseDTO> getAllOrdersByUser(Long userId, String username, boolean isAdmin) {
        UserEntity currentUser = getCurrentUser(username);
        Long targetUserId = resolveTargetUserId(userId, currentUser, isAdmin);

        List<Order> orders = this.orderRepository.findAllByUserId(targetUserId);
        return orders.stream()
                .map(this.orderMapper::toResponseDTO)
                .collect(Collectors.toList());
    }

    private Long resolveTargetUserId(Long requestedUserId, UserEntity currentUser, boolean isAdmin) {
        if (requestedUserId == null) {
            return currentUser.getId();
        }

        if (!isAdmin && !requestedUserId.equals(currentUser.getId())) {
            throw new ForbiddenException("You can only access your own orders");
        }

        return requestedUserId;
    }

    private UserEntity getCurrentUser(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new NotFoundException("User not found"));
    }

    /**
     * Get a order by ID.
     *
     * @param id Order ID.
     * @return OrderDTO.
     */
    public OrderResponseDTO findOrdersById(Long id) {
        Order order = this.orderRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Order not found with identifier: " + id));
        return this.orderMapper.toResponseDTO(order);
    }

    /**
     * Update a order
     *
     * @param orderUpdateDTO Data Transfer Object containing updated order details.
     * @return The updated OrderDTO.
     */

    @Transactional
    public OrderResponseDTO updateOrder(OrderUpdateDTO orderUpdateDTO) {
        Order existingOrder = this.orderRepository.findById(orderUpdateDTO.getId())
                .orElseThrow(() -> new NotFoundException("Order not found with identifier: " + orderUpdateDTO.getId()));

        if (!existingOrder.getStatus().equals(OrderStatus.PENDING)) {
            throw new ForbiddenException("Can not update an Order that is not PENDING state.");
        }

        existingOrder.setPrice(orderUpdateDTO.getPrice());

        existingOrder.setItems(
                orderUpdateDTO
                        .getItems()
                        .stream()
                        .map(orderItemDTO -> orderItemRepository.findById(orderItemDTO.getId())
                                .orElseThrow(() -> new NotFoundException("OrderItem not found with id: " + orderItemDTO.getId())))
                        .collect(Collectors.toList())
        );

        Order updatedOrder = orderRepository.save(existingOrder);
        return this.orderMapper.toResponseDTO(updatedOrder);
    }

    /**
     * Update order status
     *
     * @param orderId   Order ID
     * @param newStatus New status for the Order
     * @return The updated OrderDTO.
     */
    @Transactional
    public OrderResponseDTO updateOrderStatus(Long orderId, OrderStatus newStatus) {
        Order existingOrder = this.orderRepository.findById(orderId)
                .orElseThrow(() -> new NotFoundException("Order not found with identifier: " + orderId));

        if (existingOrder.getStatus().canTransitionTo(newStatus)) {
            existingOrder.setStatus(newStatus);
        } else {
            throw new InvalidOrderStatusTransitionException("Invalid advance from " + existingOrder.getStatus() +
                    " to " + newStatus);
        }

        Order updatedOrder = orderRepository.save(existingOrder);
        if (kafkaProducerService != null) {
            kafkaProducerService.sendOrderStatusChangedEvent(
                    new OrderStatusChangedEvent(existingOrder.getId(), existingOrder.getUser().getId(), newStatus)
            );
        }
        return this.orderMapper.toResponseDTO(updatedOrder);
    }

    /**
     * Delete a order by ID.
     *
     * @param id Order ID.
     */
    @Transactional
    public void deleteOrder(Long id) {
        Order order = orderRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Order not found with identifier: " + id));

        orderRepository.delete(order);
    }

}
