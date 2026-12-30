package com.storesync.product;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "suppliers")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Supplier {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "company_name", nullable = false, length = 150)
    private String companyName;

    @Column(name = "contact_person", length = 100)
    private String contactPerson;

    @Column(name = "mobile_no", length = 20)
    private String mobileNo;

    @Column(length = 150)
    private String email;

    @Column(length = 255)
    private String address;

    @Column(length = 80)
    private String city;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    public Supplier(
            String companyName,
            String contactPerson,
            String mobileNo,
            String email,
            String address,
            String city
    ) {
        this.companyName = companyName;
        this.contactPerson = contactPerson;
        this.mobileNo = mobileNo;
        this.email = email;
        this.address = address;
        this.city = city;
        this.active = true;
    }
}
