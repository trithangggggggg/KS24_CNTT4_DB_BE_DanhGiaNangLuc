package vn.rikkei.cinemabox.showtime;


import org.springframework.stereotype.Service;
import vn.rikkei.cinemabox.common.ResourceNotFoundException;

@Service

public class RoomService {
    private final RoomRepository roomRepository;

    public RoomService(RoomRepository roomRepository) {
        this.roomRepository = roomRepository;
    }

    public RoomResponse getById(Long id) {
        Room room = roomRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy phòng id=" + id));
        return RoomResponse.from(room);
    }

}
