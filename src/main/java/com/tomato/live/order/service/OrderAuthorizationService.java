package com.tomato.live.order.service;

import com.tomato.live.actor.enums.Role;
import com.tomato.live.auth.security.AuthenticatedActor;
import com.tomato.live.common.exception.ForbiddenException;
import com.tomato.live.order.entity.Order;
import org.springframework.stereotype.Component;

@Component
public class OrderAuthorizationService {

    public void requireOrderAccess(
            Order order,
            AuthenticatedActor actor) {

        boolean allowed = switch (actor.role()) {

            case CUSTOMER ->
                    order.getCustomer().getId()
                            .equals(actor.actorId());

            case RESTAURANT ->
                    order.getRestaurant().getId()
                            .equals(actor.actorId());

            case RIDER ->
                    order.getRider() != null
                            && order.getRider().getId()
                            .equals(actor.actorId());

            case ADMIN -> true;
        };

        if (!allowed) {

            throw new ForbiddenException(
                    "You do not have access to this order"
            );
        }
    }

    public void requireRestaurant(
            Order order,
            AuthenticatedActor actor) {

        if (actor.role() != Role.RESTAURANT
                || !order.getRestaurant().getId()
                .equals(actor.actorId())) {

            throw new ForbiddenException(
                    "Only the owning restaurant can "
                            + "perform this operation"
            );
        }
    }

    public void requireAssignedRider(
            Order order,
            AuthenticatedActor actor) {

        if (actor.role() != Role.RIDER
                || order.getRider() == null
                || !order.getRider().getId()
                .equals(actor.actorId())) {

            throw new ForbiddenException(
                    "Only the assigned rider can "
                            + "perform this operation"
            );
        }
    }

    public void requireCancellationPermission(
            Order order,
            AuthenticatedActor actor) {

        requireOrderAccess(order, actor);

        if (actor.role() == Role.RIDER) {

            throw new ForbiddenException(
                    "Riders cannot cancel orders"
            );
        }
    }
}