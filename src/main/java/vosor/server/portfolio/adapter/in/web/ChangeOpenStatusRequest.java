package vosor.server.portfolio.adapter.in.web;

import jakarta.validation.constraints.NotNull;

import vosor.server.portfolio.OpenStatus;

record ChangeOpenStatusRequest(@NotNull(message = ValidationMessages.REQUIRED) OpenStatus status) {
}
