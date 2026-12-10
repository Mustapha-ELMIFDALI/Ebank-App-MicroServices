package elmifdali.creditservice.dtos;

// The verified caller, read from the access token
public record Requester(String id, String name, String email, boolean advisor) {
}
