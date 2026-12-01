package vn.rikkei.cinemabox.showtime;

public class BookingDetailResponse {
    private Long id;
    private String customerName;
    private String movieTitle;
    private String startTime;
    private Integer quantity;
    private Long totalAmount;
    private String status;

    // Constructors
    public BookingDetailResponse() {}

    public BookingDetailResponse(Long id, String customerName, String movieTitle, String startTime, Integer quantity, Long totalAmount, String status) {
        this.id = id;
        this.customerName = customerName;
        this.movieTitle = movieTitle;
        this.startTime = startTime;
        this.quantity = quantity;
        this.totalAmount = totalAmount;
        this.status = status;
    }

    // Getters and Setters
    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getCustomerName() {
        return customerName;
    }

    public void setCustomerName(String customerName) {
        this.customerName = customerName;
    }

    public String getMovieTitle() {
        return movieTitle;
    }

    public void setMovieTitle(String movieTitle) {
        this.movieTitle = movieTitle;
    }

    public String getStartTime() {
        return startTime;
    }

    public void setStartTime(String startTime) {
        this.startTime = startTime;
    }

    public Integer getQuantity() {
        return quantity;
    }

    public void setQuantity(Integer quantity) {
        this.quantity = quantity;
    }

    public Long getTotalAmount() {
        return totalAmount;
    }

    public void setTotalAmount(Long totalAmount) {
        this.totalAmount = totalAmount;
    }
}