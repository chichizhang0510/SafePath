<%@ page contentType="text/html;charset=UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<!DOCTYPE html>
<html>
<head><title>SafePath Alerts</title></head>
<body>
<h1>User alerts</h1>
<table border="1">
  <tr><th>ID</th><th>User</th><th>Radius</th><th>Active</th></tr>
  <c:forEach var="a" items="${alerts}">
    <tr>
      <td><c:out value="${a.alertId}"/></td>
      <td><c:out value="${a.userId}"/></td>
      <td><c:out value="${a.radiusM}"/></td>
      <td><c:out value="${a.activeFlag}"/></td>
    </tr>
  </c:forEach>
</table>
</body>
</html>
