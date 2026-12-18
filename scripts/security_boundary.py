"""Fail closed on forbidden coordinates in either aggregate CycloneDX inventory."""
from urllib.parse import unquote


def check_component(purl):
    coordinate = unquote(purl.split('@', 1)[0])
    group, artifact = coordinate.removeprefix('pkg:maven/').split('/', 1)
    if (group == 'org.springframework' or group.startswith('org.springframework.')
            or artifact.startswith(('quarkus-spring-', 'quarkus-smallrye-jwt'))
            or artifact in ('ddd4j-auth-security', 'ddd4j-quarkus-auth-security')):
        raise ValueError('Forbidden Quarkus dependency: ' + coordinate)
