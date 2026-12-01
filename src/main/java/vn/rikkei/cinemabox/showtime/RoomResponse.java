package vn.rikkei.cinemabox.showtime;

public record RoomResponse(
        Long id,
        String roomName,
        Integer totalSeats
) {
    public static RoomResponse from(Room r) {
        return new RoomResponse(r.getId(), r.getName(), r.getTotalSeats());
    }

}
