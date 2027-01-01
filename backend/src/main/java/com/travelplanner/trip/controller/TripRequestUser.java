package com.travelplanner.trip.controller;

import java.util.UUID;

final class TripRequestUser {
  private TripRequestUser() {}

  static UUID requireUser(UUID userId) {
    if (userId == null) {
      throw new SignInRequired();
    }
    return userId;
  }

  static final class SignInRequired extends RuntimeException {
    private static final long serialVersionUID = 1L;
  }
}
