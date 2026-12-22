package com.example.bank;
public class Customer {

    private static int customerCounter = 1000;

    private final String customerId;
    private String name;
    private String email;
    private String phone;

    // Constructor
    public Customer(String name, String email, String phone) {

        this.customerId = "CUST" + (++customerCounter);

        this.name = name;
        this.email = email;
        this.phone = phone;
    }

    // Get customer ID
    public String getCustomerId() {
        return customerId;
    }
    public String getId() {
        return customerId;
    }

    // Get customer name
    public String getName() {
        return name;
    }

    // Update customer name
    public void setName(String name) {
        this.name = name;
    }

    // Get email
    public String getEmail() {
        return email;
    }

    // Update email
    public void setEmail(String email) {
        this.email = email;
    }

    // Get phone number
    public String getPhone() {
        return phone;
    }

    // Update phone number
    public void setPhone(String phone) {
        this.phone = phone;
    }

    // Display customer details
    public void displayCustomerDetails() {

        System.out.println("\n----- CUSTOMER DETAILS -----");

        System.out.println("Customer ID : " + customerId);
        System.out.println("Name        : " + name);
        System.out.println("Email       : " + email);
        System.out.println("Phone       : " + phone);
    }

    @Override
    public String toString() {
        return "Customer ID: " + customerId
                + ", Name: " + name
                + ", Email: " + email
                + ", Phone: " + phone;
    }
}
