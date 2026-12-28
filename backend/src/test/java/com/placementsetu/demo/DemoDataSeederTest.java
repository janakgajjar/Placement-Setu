package com.placementsetu.demo;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.placementsetu.application.repository.ApplicationRepository;
import com.placementsetu.application.repository.ApplicationStatusHistoryRepository;
import com.placementsetu.company.repository.CompanyRepository;
import com.placementsetu.placement.repository.DriveSkillRepository;
import com.placementsetu.placement.repository.PlacementDriveRepository;
import com.placementsetu.resume.repository.ResumeRepository;
import com.placementsetu.student.repository.*;
import com.placementsetu.user.entity.User;
import com.placementsetu.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DemoDataSeederTest {

    @Mock private UserRepository userRepository;
    @Mock private CompanyRepository companyRepository;
    @Mock private StudentProfileRepository studentProfileRepository;
    @Mock private SkillRepository skillRepository;
    @Mock private StudentSkillRepository studentSkillRepository;
    @Mock private ProjectRepository projectRepository;
    @Mock private CertificationRepository certificationRepository;
    @Mock private PlacementDriveRepository placementDriveRepository;
    @Mock private DriveSkillRepository driveSkillRepository;
    @Mock private ApplicationRepository applicationRepository;
    @Mock private ApplicationStatusHistoryRepository statusHistoryRepository;
    @Mock private ResumeRepository resumeRepository;
    @Mock private PasswordEncoder passwordEncoder;

    private DemoDataSeeder createSeeder(String demoPassword) {
        DemoDataSeeder seeder = new DemoDataSeeder(
                userRepository, companyRepository, studentProfileRepository,
                skillRepository, studentSkillRepository, projectRepository,
                certificationRepository, placementDriveRepository, driveSkillRepository,
                applicationRepository, statusHistoryRepository, resumeRepository,
                passwordEncoder
        );
        ReflectionTestUtils.setField(seeder, "demoPassword", demoPassword);
        return seeder;
    }

    @Test
    void seederIsRestrictedStrictlyToDemoProfile() {
        Profile profile = DemoDataSeeder.class.getAnnotation(Profile.class);
        assertThat(profile).isNotNull();
        assertThat(profile.value()).containsExactly("demo");
    }

    @Test
    void missingDemoPassword_throwsIllegalStateException() {
        DemoDataSeeder seeder = createSeeder("   ");
        assertThatThrownBy(seeder::run)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("app.demo.default-password");
    }

    @Test
    void seederRun_neverLogsPlaintextPassword() {
        String dummySecret = "DummyDemoSecret#98765";
        Logger logger = (Logger) LoggerFactory.getLogger(DemoDataSeeder.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);

        try {
            when(userRepository.findByEmailIgnoreCase("officer@vidyapith.edu")).thenReturn(Optional.empty());
            when(passwordEncoder.encode(dummySecret)).thenReturn("hashed-dummy");
            when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
            when(companyRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
            when(skillRepository.findByNameIgnoreCase(any())).thenReturn(Optional.empty());
            when(skillRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
            when(studentProfileRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
            when(placementDriveRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
            when(applicationRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            DemoDataSeeder seeder = createSeeder(dummySecret);
            seeder.run();

            assertThat(appender.list)
                    .extracting(ILoggingEvent::getFormattedMessage)
                    .noneMatch(msg -> msg.contains(dummySecret));
        } finally {
            logger.detachAppender(appender);
        }
    }
}
