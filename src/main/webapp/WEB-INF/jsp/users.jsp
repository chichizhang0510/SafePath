<%@ page contentType="text/html;charset=UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<!DOCTYPE html>
<html>
<head><title>SafePath Users</title></head>
<body>
<h1>Users</h1>
<table border="1">
  <tr><th>ID</th><th>Email</th><th>Created</th></tr>
  <c:forEach var="u" items="${users}">
    <tr>
      <td><c:out value="${u.userId}"/></td>
      <td><c:out value="${u.email}"/></td>
      <td><c:out value="${u.createdAt}"/></td>
    </tr>
  </c:forEach>
</table>
</body>
</html>
