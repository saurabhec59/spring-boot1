package com.tl.spring_boot1.support;

import com.tl.spring_boot1.model.User;

public class UserBuilder {
    private Integer id = 1;
    private String name = "TestUser1";
    private Integer age = 20;
    private String email = "user1@test.com";
    private String city = "Rome";
    private String password = "testuserpass1";
    private String role = "USER";

    public static UserBuilder aUser(){
        return new UserBuilder();
    }

    public UserBuilder withId(Integer id){
        this.id = id;
        return this;
    }

    public UserBuilder withName(String name){
        this.name = name;
        return this;
    }

    public UserBuilder withAge(Integer age){
        this.age = age;
        return this;
    }

    public UserBuilder withEmail(String email){
        this.email = email;
        return this;
    }

    public UserBuilder withCity(String city){
        this.city = city;
        return this;
    }

    public UserBuilder withPassword(String password){
        this.password = password;
        return this;
    }

    public UserBuilder withRole(String role){
        this.role = role;
        return this;
    }

    public User build(){
        User user = new User();
        user.setId(id);
        user.setName(name);
        user.setAge(age);
        user.setEmail(email);
        user.setCity(city);
        user.setPassword(password);
        user.setRole(role);
        return user;
    }
}
