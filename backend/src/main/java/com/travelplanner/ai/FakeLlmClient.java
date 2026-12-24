package com.travelplanner.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.LocalDate;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("!ai-live")
final class FakeLlmClient implements LlmClient {
  public String complete(Task task, ObjectNode input) {
    return switch (task) {
      case GENERATE -> generate(input).toString();
      case CHAT -> chat(input).toString();
    };
  }

  private ObjectNode generate(ObjectNode input) {
    var output = input.objectNode();
    var days = output.putArray("days");
    var trip = input.path("trip");
    var first = LocalDate.parse(trip.get("start_date").asText());
    var last = LocalDate.parse(trip.get("end_date").asText());
    for (var date = first; !date.isAfter(last); date = date.plusDays(1)) {
      int index = days.size() + 1;
      var items =
          days.addObject().put("day_index", index).put("theme", "Sample " + date).putArray("items");
      if (date.equals(first)) {
        for (var place : input.path("preferences").path("must_visit")) {
          items.addObject().put("type", "attraction").set("place_id", place.get("place_id"));
        }
      }
      items.addObject().put("type", "custom").put("title", "Explore " + trip.get("city").asText());
    }
    return output;
  }

  private ObjectNode chat(ObjectNode input) {
    var output = input.objectNode();
    var messages = input.withArray("messages");
    String text = messages.get(messages.size() - 1).path("content").asText();
    var itinerary = (ObjectNode) input.get("itinerary");
    var days = itinerary.withArray("days");
    if (text.equals("把第一项移到第二天") && days.size() >= 2 && !days.get(0).path("items").isEmpty()) {
      var moved = ((ObjectNode) days.get(0)).withArray("items").remove(0);
      ((ObjectNode) days.get(1)).withArray("items").add(moved);
      for (var day : days) {
        ((ObjectNode) day).remove("hotel");
        flattenPlaces(day.path("items"));
      }
      flattenPlaces(itinerary.path("unscheduled"));
      output.put("reply", "已将第一项移到第二天。").set("itinerary", itinerary);
    } else {
      output.put("reply", "模拟模式下行程未变。").putNull("itinerary");
    }
    return output;
  }

  private void flattenPlaces(JsonNode items) {
    for (var item : items) {
      var obj = (ObjectNode) item;
      var place = obj.remove("place");
      if (place != null && !place.isNull()) obj.set("place_id", place.get("place_id"));
    }
  }
}
