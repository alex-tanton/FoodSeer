import React from 'react';
import { BrowserRouter as Router, Routes, Route, Navigate } from 'react-router-dom';
import Login from './pages/Login';
import Register from './pages/Register';
import Preferences from './pages/Preferences';
import Recommendations from './pages/Recommendations';
import Inventory from './pages/Inventory';
import CreateOrder from './pages/CreateOrder';
import Orders from './pages/Orders';
import OrderManagement from './pages/OrderManagement';
import InventoryManagement from './pages/InventoryManagement';
import UserManagement from './pages/UserManagement';
import Chatbot from './pages/Chatbot';
import Quiz from './pages/Quiz';
import PersonalDiet from './pages/PersonalDiet';
// the new per-day calorie-consumption history page, linked from Personal Diet's "History" button
import CalorieHistory from './pages/CalorieHistory';
import MealPlan from './pages/mealplan/MealPlan';
import AdminRoute from './components/AdminRoute';
import Dashboard from './pages/Dashboard';
import Navigation from './components/Navigation';
import DriverDashboard from './pages/DriverDashboard';
import AllergyIncidents from './pages/AllergyIncidents';
import SafetyNotices from './pages/SafetyNotices';
import SurplusMarketplace from './pages/SurplusMarketplace';
import RescueDeals from './pages/rescue/RescueDeals';
import RescueManage from './pages/rescue/RescueManage';
import GroupDiningHub from './pages/group/GroupDiningHub';
import GroupRoom from './pages/group/GroupRoom';
import AllergenAudit from './pages/audit/AllergenAudit';
import { isAuthenticated } from './services/api';

// Protected Route component
const ProtectedRoute = ({ children }) => {
  return isAuthenticated() ? children : <Navigate to="/" />;
};

// Layout component that includes navigation for authenticated pages
const AppLayout = ({ children }) => {
  return (
    <div className="app-layout">
      <Navigation />
      <div className="app-content">{children}</div>
    </div>
  );
};

function App() {
  return (
    <Router>
      <div className="App">
        <Routes>
          {/* Public routes */}
          <Route path="/" element={<Login />} />
          <Route path="/register" element={<Register />} />

          {/* Protected routes with navigation */}
          <Route
            path="/preferences"
            element={
              <ProtectedRoute>
                <Preferences />
              </ProtectedRoute>
            }
          />
          <Route
            path="/chatbot"
            element={
              <ProtectedRoute>
                <AppLayout>
                  <Chatbot />
                </AppLayout>
              </ProtectedRoute>
            }
          />
          <Route
            path="/quiz"
            element={
              <ProtectedRoute>
                <AppLayout>
                  <Quiz />
                </AppLayout>
              </ProtectedRoute>
            }
          />
          <Route
            path="/recommendations"
            element={
              <ProtectedRoute>
                <AppLayout>
                  <Recommendations />
                </AppLayout>
              </ProtectedRoute>
            }
          />
          <Route
            path="/personal-diet"
            element={
              <ProtectedRoute>
                <AppLayout>
                  <PersonalDiet />
                </AppLayout>
              </ProtectedRoute>
            }
          />
          {/* Weekly meal plan built on Personal Diet's calorie target */}
          <Route
            path="/meal-plan"
            element={
              <ProtectedRoute>
                <AppLayout>
                  <MealPlan />
                </AppLayout>
              </ProtectedRoute>
            }
          />
          {/* Calorie history: per-day consumption, linked from Personal Diet's "History" button */}
          <Route
            path="/calorie-history"
            element={
              <ProtectedRoute>
                <AppLayout>
                  <CalorieHistory />
                </AppLayout>
              </ProtectedRoute>
            }
          />
          <Route
            path="/inventory-dashboard"
            element={
              <AdminRoute>
                <AppLayout>
                  <Dashboard />
                </AppLayout>
              </AdminRoute>
            }
          />

          <Route
            path="/inventory"
            element={
              <ProtectedRoute>
                <AppLayout>
                  <Inventory />
                </AppLayout>
              </ProtectedRoute>
            }
          />
          <Route
            path="/create-order"
            element={
              <ProtectedRoute>
                <AppLayout>
                  <CreateOrder />
                </AppLayout>
              </ProtectedRoute>
            }
          />
          <Route
            path="/orders"
            element={
              <ProtectedRoute>
                <AppLayout>
                  <Orders />
                </AppLayout>
              </ProtectedRoute>
            }
          />
          {/* Admin-only Order Dashboard route */}
          <Route
            path="/order-dashboard"
            element={
              <AdminRoute>
                <AppLayout>
                  <Dashboard type="orders" />
                </AppLayout>
              </AdminRoute>
            }
          />

          {/* Staff & Admin routes */}
          <Route
            path="/order-management"
            element={
              <ProtectedRoute>
                <AppLayout>
                  <OrderManagement />
                </AppLayout>
              </ProtectedRoute>
            }
          />
          <Route
            path="/inventory-management"
            element={
              <ProtectedRoute>
                <AppLayout>
                  <InventoryManagement />
                </AppLayout>
              </ProtectedRoute>
            }
          />

          {/* Admin-only routes */}
          <Route
            path="/users"
            element={
              <ProtectedRoute>
                <AppLayout>
                  <UserManagement />
                </AppLayout>
              </ProtectedRoute>
            }
          />

          <Route
            path="/driver-dashboard"
            element={
              <ProtectedRoute>
                <AppLayout>
                  <DriverDashboard />
                </AppLayout>
              </ProtectedRoute>
            }
          />

          {/* Allergy trace-back: staff incident page and customer notices */}
          <Route
            path="/allergy-incidents"
            element={
              <ProtectedRoute>
                <AppLayout>
                  <AllergyIncidents />
                </AppLayout>
              </ProtectedRoute>
            }
          />
          <Route
            path="/notices"
            element={
              <ProtectedRoute>
                <AppLayout>
                  <SafetyNotices />
                </AppLayout>
              </ProtectedRoute>
            }
          />

          <Route
            path="/surplus"
            element={
              <ProtectedRoute>
                <AppLayout>
                  <SurplusMarketplace />
                </AppLayout>
              </ProtectedRoute>
            }
          />

          <Route
            path="/rescue"
            element={
              <ProtectedRoute>
                <AppLayout>
                  <RescueDeals />
                </AppLayout>
              </ProtectedRoute>
            }
          />

          <Route
            path="/allergen-audit"
            element={
              <ProtectedRoute>
                <AppLayout>
                  <AllergenAudit />
                </AppLayout>
              </ProtectedRoute>
            }
          />

          <Route
            path="/rescue/manage"
            element={
              <ProtectedRoute>
                <AppLayout>
                  <RescueManage />
                </AppLayout>
              </ProtectedRoute>
            }
          />

          <Route
            path="/group-dining"
            element={
              <ProtectedRoute>
                <AppLayout>
                  <GroupDiningHub />
                </AppLayout>
              </ProtectedRoute>
            }
          />

          <Route
            path="/group-dining/:sessionCode"
            element={
              <ProtectedRoute>
                <AppLayout>
                  <GroupRoom />
                </AppLayout>
              </ProtectedRoute>
            }
          />

          {/* Catch all - redirect to login */}
          <Route path="*" element={<Navigate to="/" />} />
        </Routes>
      </div>
    </Router>
  );
}

export default App;
