package vn.rikkei.cinemabox.customer;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.rikkei.cinemabox.common.ApiException;
import vn.rikkei.cinemabox.common.PageResponse;

@RestController
@RequestMapping("/api/customers")
public class CustomerController {
    private final CustomerService customers;

    public CustomerController(CustomerService customers) {
        this.customers = customers;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CustomerResponse create(@Valid @RequestBody CreateCustomerRequest request) {
        return customers.create(request);
    }

    @GetMapping("/{id}")
    public CustomerResponse getById(@PathVariable Long id) {
        return customers.getById(id);
    }

    @GetMapping
    public PageResponse<CustomerResponse> list(@RequestParam(required = false) String page,
                                               @RequestParam(required = false) String size) {
        try {
            int pageNumber = page == null ? 0 : Integer.parseInt(page);
            int pageSize = size == null ? 8 : Integer.parseInt(size);
            return customers.list(pageNumber, pageSize);
        } catch (NumberFormatException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "BAD_REQUEST", "page và size phải là số nguyên");
        }
    }
}
