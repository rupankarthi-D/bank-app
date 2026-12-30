
package com.example.bank;

public class Customer {

    private static int customerCounter = 1000;

    private final String customerId;
    private String name;
    private String email;
    private String phone;

    // Automatically generate a new customer ID.
    public Customer(String name, String email) {
        this.customerId = "CUST" + (++customerCounter);
        this.name = name;
        this.email = email;
        this.phone = "";
    }

    // Constructor used when loading an existing customer from MySQL.
    public Customer(String customerId, String name, String email) {
        this.customerId = customerId;
        this.name = name;
        this.email = email;
        this.phone = "";
    }

    public static void syncCounterFrom(String existingCustomerId) {
        if (existingCustomerId != null &&
                existingCustomerId.startsWith("CUST")) {

            try {
                int number = Integer.parseInt(
                    existingCustomerId.substring(4)
                );

                if (number > customerCounter) {
                    customerCounter = number;
                }

            } catch (NumberFormatException e) {
                // Ignore invalid customer IDs.
            }
        }
    }

    public String getCustomerID() {
        return customerId;
    }

    public String getId() {
        return customerId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public void displayCustomerDetails() {
        System.out.println("Customer ID: " + customerId);
        System.out.println("Customer Name: " + name);
        System.out.println("Customer Email: " + email);
    }

    @Override
    public String toString() {
        return "Customer ID: " + customerId +
               ", Name: " + name +
               ", Email: " + email;
    }
}
