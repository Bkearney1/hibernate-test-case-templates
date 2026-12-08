package org.hibernate.bugs;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import org.hibernate.cfg.AvailableSettings;
import org.hibernate.query.Query;
import org.hibernate.testing.orm.junit.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Timestamp;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;

/**
 *modelled after OrmUNitTestCase
 *
 * Query.setProperties(Map) rejects values whose runtime class
 * is a subclass of the expected parameter type.
 *
 * AbstractCommonQueryContract.determineType() performs the
 * Class.isAssignableFrom() cgheck
 *
 * example: a GregorianCalendar is rejected when the
 * expected parameter type is Calendar.
 *
 * The same values are accepted by setParameter(String, Object).
 *
 */
@DomainModel(annotatedClasses = SetPropertiesSubclassValueTest.Ticket.class)
@ServiceRegistry(		settings = {
		// For your own convenience to see generated queries:
		@Setting(name = AvailableSettings.SHOW_SQL, value = "true"),
		@Setting(name = AvailableSettings.FORMAT_SQL, value = "true"),
		// @Setting( name = AvailableSettings.GENERATE_STATISTICS, value = "true" ),

		// Add your own settings that are a part of your quarkus configuration:
		// @Setting( name = AvailableSettings.SOME_CONFIGURATION_PROPERTY, value = "SOME_VALUE" ),
})
@SessionFactory
class SetPropertiesSubclassValueTest {

	@Entity(name = "Ticket")
	public static class Ticket {
		@Id
		Long id;
		Calendar receivedTime;
		Date modifiedDate;

		public Ticket() {
		}

		Ticket(Long id, Calendar receivedTime, Date modifiedDate) {
			this.id = id;
			this.receivedTime = receivedTime;
			this.modifiedDate = modifiedDate;
		}
	}

	@BeforeEach
	void setUp(SessionFactoryScope scope) {
		Calendar now = Calendar.getInstance();
		scope.inTransaction( session -> session.persist( new Ticket( 1L, now, now.getTime() ) ) );
	}

	@AfterEach
	void tearDown(SessionFactoryScope scope) {
		scope.inTransaction(session ->
				session.createMutationQuery("delete from Ticket")
						.executeUpdate()
		);
	}

	private static Calendar yesterday() {
		Calendar c = Calendar.getInstance();
		c.add( Calendar.DAY_OF_MONTH, -1 );
		return c;
	}

	// ---- the bug -------------------------------------------------------------------------

	@Test
	void setPropertiesMapWithCalendarValue(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			Calendar after = yesterday();
			assertThat( after ).isInstanceOf( GregorianCalendar.class ); // always true for Calendar.getInstance()

			Map<String, Object> params = new HashMap<>();
			params.put( "after", after );

			Query<Ticket> query = session.createQuery( "from Ticket t where t.receivedTime > :after", Ticket.class );
			query.setProperties( params ); // 7.x bug

			List<Ticket> result = query.getResultList();
			assertThat( result ).hasSize( 1 );
		} );
	}

	@Test
	void setPropertiesMapWithTimestampValueForDateAttribute(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			Map<String, Object> params = new HashMap<>();
			params.put( "after", new Timestamp( yesterday().getTimeInMillis() ) );

			Query<Ticket> query = session.createQuery( "from Ticket t where t.modifiedDate > :after", Ticket.class );
			query.setProperties( params ); // 7.x bug

			assertThat( query.getResultList() ).hasSize( 1 );
		} );
	}

	//  controls .... it works via the single set param

	@Test
	void setParameterWithCalendarValue(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			List<Ticket> result = session.createQuery( "from Ticket t where t.receivedTime > :after", Ticket.class )
					.setParameter( "after", yesterday() )
					.getResultList();
			assertThat( result ).hasSize( 1 );
		} );
	}

	@Test
	void setParameterWithTimestampValueForDateAttribute(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			List<Ticket> result = session.createQuery( "from Ticket t where t.modifiedDate > :after", Ticket.class )
					.setParameter( "after", new Timestamp( yesterday().getTimeInMillis() ) )
					.getResultList();
			assertThat( result ).hasSize( 1 );
		} );
	}
}
