package vn.rikkei.cinemabox.customer;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateCustomerRequest(
        @NotBlank @Size(min = 2, max = 80) String fullName,
        @NotBlank @Email @Size(max = 150) String email,
        @Pattern(regexp = "0[0-9]{9}", message = "Số điện thoại phải có 10 chữ số và bắt đầu bằng 0") String phone,
        @Pattern(regexp = "STANDARD|GOLD", message = "Hạng thành viên phải là STANDARD hoặc GOLD") String memberLevel) {

    public CreateCustomerRequest {
        if (fullName != null) {
            fullName = fullName.strip();
        }
    }
}
