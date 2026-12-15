package com.mangavault.auth;

import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface ProfileMapper {
  record Profile(String username, String role) {}

  Profile view(Account source);
}
