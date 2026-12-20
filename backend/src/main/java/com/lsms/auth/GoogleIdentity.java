package com.lsms.auth;

/** Our own view of a verified Google account, mapped from Google's tokeninfo response. */
public record GoogleIdentity(String subject, String email, String name, String picture) {}
