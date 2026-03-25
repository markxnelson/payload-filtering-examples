package com.example.student;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class StudentController {

    private static final Student STUDENT = new Student(
            1L,
            "Jane",
            "Smith",
            "jane.smith@example.com",
            "555-867-5309",
            "123 Maple Street",
            "Springfield",
            "IL",
            "62701",
            "2000-04-15"
    );

    @GetMapping("/student/{id}")
    public Student getStudent(@PathVariable long id) {
        return STUDENT;
    }
}
