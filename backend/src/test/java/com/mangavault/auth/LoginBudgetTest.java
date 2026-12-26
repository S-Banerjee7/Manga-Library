package com.mangavault.auth;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.*;

class LoginBudgetTest {
  @Test void onlyLoginPostsShareTheBudget() throws Exception {
    var budget = new LoginBudget(2);
    for (int i=0; i<4; i++) {
      var request = new MockHttpServletRequest(i==0?"GET":"POST", "/api/login");
      request.setServletPath("/api/login");
      var response = new MockHttpServletResponse();
      budget.doFilter(request,response,new MockFilterChain());
      assertEquals(i==3?429:200,response.getStatus());
      if(i==3) assertEquals("60",response.getHeader("Retry-After"));
    }
  }
}
