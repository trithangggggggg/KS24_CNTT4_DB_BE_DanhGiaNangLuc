package vn.rikkei.cinemabox.showtime;

public record RoomResponse(
        Long id,
        String name,
        Integer totalSeats,
        long showtimeCount
) {
    public static RoomResponse from(Room r, long showtimeCount) {
        return new RoomResponse(r.getId(), r.getName(), r.getTotalSeats(), showtimeCount);
    }

}
